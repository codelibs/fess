import * as api from "./api.js";
import { base64urlToBuffer, bufferToBase64url, sanitizeAdminHtml } from "./format.js";
import { t } from "./i18n.js";
import * as router from "./router.js";

// What the last /auth/me probe, login or logout established: "in", "out", or "unknown"
// (before the probe, or when the probe failed on the network or the server).
let authState = "unknown";
// The logged-in user from /auth/me or /auth/login; null for a guest or an unknown state.
let currentUser = null;
// True while the login modal must stay open: login is required and nobody is logged in.
let loginLocked = false;
// Username and password of a login whose password must be changed
// (password_change_required). Held in memory only, until the change ends or the modal closes.
let pendingPasswordChange = null;
// { user } of a login whose fess:auth:login is held back while the new-password step is shown.
// The event makes the page reload its config and re-run the route; a browser's password manager
// then takes the login as finished and reports the password, which has to be changed, as weak
// before the user can change it. Sent when the step ends (change done, or the modal closed).
let pendingLoginAnnounce = null;

// True while a password_change_required answer is being turned into a new login (see
// onPasswordChangeRequired); the other requests of the page answer the same at the same time.
let passwordChangeLogout = false;
// True from the moment onPasswordChangeRequired asks for a local account's login until the login
// modal closes. The page re-runs its route meanwhile, and with login.required that asks for a
// login again, which must not leave for the identity provider under the open modal.
let localLoginAsked = false;

/**
 * Tell the page the login state was set (fess:auth:state), whatever set it: the probe, a login, a
 * logout or endSession(). What shows data of the previous user drops it.
 */
function announceAuthState() {
  document.dispatchEvent(new CustomEvent("fess:auth:state"));
}

/** Tell the page a login finished (fess:auth:login). */
function announceLogin(user) {
  pendingLoginAnnounce = null;
  document.dispatchEvent(new CustomEvent("fess:auth:login", { detail: user }));
}

/**
 * Returns true when the login link should be shown.
 * The `login_link` feature flag (from /api/v2/ui/config) can be false to
 * hide login UI entirely. Defaults to true when missing.
 */
export function isLoginLinkEnabled() {
  const features = api.getConfig()?.features || {};
  return features.login_link !== false;
}

/** The logged-in user, or null for a guest or while the login state is unknown. */
export function getCurrentUser() {
  return currentUser;
}

/** True when Fess requires login for the search pages (login.required). */
export function isLoginRequired() {
  return api.getConfig()?.login_required === true;
}

/**
 * True when the search pages must wait for a login: login is required and the auth probe
 * confirmed a guest. An unknown state (the probe failed on the network or the server)
 * keeps the gate open, so a broken server cannot bounce the user through login in a loop.
 */
export function isLoginGateClosed() {
  return isLoginRequired() && authState === "out";
}

export async function probeMe() {
  try {
    const env = await api.get("/auth/me");
    // /auth/me always returns HTTP 200 with { authenticated, user? }. Only show the
    // user dropdown when actually authenticated; otherwise show the guest login link
    // (header.jsp parity: username!='guest' → dropdown, else → login link).
    if (env && env.authenticated && env.user) {
      setLoggedIn(env.user);
      return env.user;
    }
    setLoggedOut();
    return null;
  } catch (e) {
    // 401 / auth_required → not logged in; expected and silent.
    // V2ErrorCode emits lowercase snake_case wire codes ("auth_required"); the
    // uppercase spelling is kept alongside it so the branch survives either form.
    if (e.code === "auth_required" || e.code === "AUTH_REQUIRED" || e.httpStatus === 401) {
      setLoggedOut();
      return null;
    }
    // Network-class errors (fetch rejection → NetworkError, or HTTP 5xx/0) →
    // surface a diagnostic without treating the user as logged out.
    const isNetworkClass =
      e.name === "NetworkError" ||
      (e.httpStatus != null && (e.httpStatus === 0 || e.httpStatus >= 500));
    if (isNetworkClass) {
      console.warn("[fess] probeMe: network/server error", e);
      document.dispatchEvent(new CustomEvent("fess:auth:network-error", { detail: { error: e } }));
      const meta = document.getElementById("results-meta");
      if (meta) meta.textContent = t("error.network");
      // Do not call setLoggedOut() — auth state is unknown, not confirmed gone.
      authState = "unknown";
      return null;
    }
    // All other errors: log and treat as logged out (preserve safety net).
    console.warn("[fess] probeMe: unexpected error", e);
    setLoggedOut();
    return null;
  }
}

/**
 * Build and return a Bootstrap dropdown node for a logged-in user.
 * All DOM construction uses createElement (no innerHTML).
 *
 * @param {object} user - user payload from /api/v2/auth/me
 * @returns {HTMLElement} the dropdown wrapper div
 */
export function buildUserDropdown(user) {
  // Tag-parity with header.jsp logged-in block:
  //   div.dropdown
  //     > a#userMenu.nav-link.dropdown-toggle > i.fa.fa-fw.fa-user + span(name)
  //     > div.dropdown-menu[aria-labelledby=userMenu]
  //         > a.dropdown-item (profile)?  + a.dropdown-item (admin)?  + a.dropdown-item (logout)
  const displayName = user.name || user.username || user.user_id || "";

  // Wrapper
  const wrapper = document.createElement("div");
  wrapper.className = "dropdown";

  // Toggle is an <a id="userMenu"> (JSP parity), not a button.
  const toggle = document.createElement("a");
  toggle.id = "userMenu";
  toggle.className = "nav-link dropdown-toggle";
  toggle.href = "#";
  toggle.setAttribute("role", "button");
  toggle.setAttribute("data-bs-toggle", "dropdown");
  toggle.setAttribute("aria-haspopup", "true");
  toggle.setAttribute("aria-expanded", "false");

  const icon = document.createElement("i");
  icon.className = "fa fa-fw fa-user";
  icon.setAttribute("aria-hidden", "true");
  toggle.appendChild(icon);
  toggle.appendChild(document.createTextNode(" "));

  const nameSpan = document.createElement("span");
  nameSpan.id = "user-name";
  nameSpan.textContent = displayName;
  toggle.appendChild(nameSpan);

  wrapper.appendChild(toggle);

  // Dropdown menu — direct a.dropdown-item children (no ul/li), JSP parity.
  const menu = document.createElement("div");
  menu.className = "dropdown-menu";
  menu.setAttribute("aria-labelledby", "userMenu");

  // Profile item — only when user.editable !== false
  if (user.editable !== false) {
    const profileA = document.createElement("a");
    profileA.className = "dropdown-item";
    profileA.href = "profile";
    profileA.setAttribute("data-spa", "");
    profileA.setAttribute("data-i18n", "nav.profile");
    profileA.textContent = t("nav.profile");
    menu.appendChild(profileA);
  }

  // Administration item — only when user.admin === true
  if (user.admin === true) {
    const adminA = document.createElement("a");
    adminA.className = "dropdown-item";
    adminA.href = "admin/";
    adminA.setAttribute("data-i18n", "nav.administration");
    adminA.textContent = t("nav.administration");
    menu.appendChild(adminA);
  }

  // Logout item — an a.dropdown-item (JSP uses la:link /logout/). Keeps id
  // #logout-btn so the existing click handler in setLoggedIn() wires to it.
  const logoutBtn = document.createElement("a");
  logoutBtn.className = "dropdown-item";
  logoutBtn.id = "logout-btn";
  logoutBtn.href = "#";
  logoutBtn.setAttribute("role", "button");
  logoutBtn.setAttribute("data-i18n", "auth.logout");
  logoutBtn.textContent = t("auth.logout");
  menu.appendChild(logoutBtn);

  wrapper.appendChild(menu);
  return wrapper;
}

/**
 * Build the guest login control inside #auth-controls (the li.nav-item).
 * header.jsp parity: a.nav-link[/login] > i.fa.fa-fw.fa-sign-in + span(Login).
 * Default action opens the SPA login modal; with SSO it is a direct link.
 */
export function buildLoginLink() {
  const cfg = api.getConfig() || {};
  const features = cfg.features || {};
  const a = document.createElement("a");
  a.className = "nav-link";
  a.id = "login-btn";
  a.setAttribute("role", "button");
  if (features.sso_enabled && features.login_link) {
    a.href = features.login_link;
  } else {
    a.href = "login";
    a.setAttribute("data-bs-toggle", "modal");
    a.setAttribute("data-bs-target", "#login-modal");
  }
  const icon = document.createElement("i");
  icon.className = "fa fa-fw fa-sign-in";
  icon.setAttribute("aria-hidden", "true");
  a.appendChild(icon);
  a.appendChild(document.createTextNode(" "));
  const span = document.createElement("span");
  span.setAttribute("data-i18n", "auth.login");
  span.textContent = t("auth.login");
  a.appendChild(span);
  return a;
}

function setLoggedIn(user) {
  authGeneration++;
  api.setAuthenticated(true);
  authState = "in";
  currentUser = user;
  announceAuthState();
  const controls = document.getElementById("auth-controls");
  if (!controls) return;

  // Remove the dynamic login link and any prior dropdown.
  const loginBtn = document.getElementById("login-btn");
  if (loginBtn) loginBtn.remove();
  const existingDropdown = document.getElementById("user-dropdown");
  if (existingDropdown) existingDropdown.remove();

  // Build and insert the user dropdown into the li.nav-item host.
  const dropdown = buildUserDropdown(user);
  dropdown.id = "user-dropdown";
  controls.appendChild(dropdown);

  // Wire the logout link inside the freshly-built dropdown.
  const newLogoutBtn = dropdown.querySelector("#logout-btn");
  if (newLogoutBtn) {
    newLogoutBtn.addEventListener("click", async (ev) => {
      ev.preventDefault();
      let logoutEnv;
      loggingOut = true;
      try {
        logoutEnv = await requestLogout();
        await rotateCsrf(logoutEnv);
      } catch (e) {
        // Still signed in: keep showing it, so that nobody leaves the browser taking it for a logout.
        window.alert(`${t("auth.logout")}: ${t(e && e.name === "NetworkError" ? "error.network" : "error.server")}`);
        return;
      } finally {
        loggingOut = false;
      }
      setLoggedOut();
      router.markLogout();
      // JSP parity (LogoutAction): with SSO single logout, continue to the identity
      // provider's logout URL. Only http(s) URLs are followed. Without one, a site with SSO and
      // required login ends on the login page: re-gating this page would go to /sso/, where the
      // identity provider's session signs the user straight back in.
      const ssoGated = isLoginRequired() && api.getConfig()?.features?.sso_enabled === true;
      const redirectUrl = ssoLogoutUrl(logoutEnv) ?? (ssoGated ? "login/" : null);
      document.dispatchEvent(new CustomEvent("fess:auth:logout", { detail: { fromUserMenu: true, redirecting: redirectUrl !== null } }));
      if (redirectUrl) router.redirect(redirectUrl, { replace: true });
    });
  }
}

/**
 * Ask the server to end the session. A failure that leaves the session in place, most often a CSRF
 * token gone stale under an open page, is tried once more with a new token.
 *
 * @returns {Promise<object|null>} the logout response, or null when the session had already ended
 * @throws the error of the second try
 */
async function requestLogout() {
  for (let attempt = 1; ; attempt++) {
    try {
      return await api.post("/auth/logout", {});
    } catch (e) {
      if (await isSessionEnded(e)) return null;
      if (attempt === 2) throw e;
    }
    await rotateCsrf();
  }
}

function setLoggedOut() {
  authGeneration++;
  api.setAuthenticated(false);
  authState = "out";
  currentUser = null;
  announceAuthState();
  const controls = document.getElementById("auth-controls");
  const existingDropdown = document.getElementById("user-dropdown");
  if (existingDropdown) existingDropdown.remove();
  const existingLogin = document.getElementById("login-btn");
  if (existingLogin) existingLogin.remove();
  if (!controls) return;
  // Only show the login link when the login_link feature is enabled (D.3).
  if (isLoginLinkEnabled()) {
    controls.appendChild(buildLoginLink());
  }
}

/**
 * End the client side of a session the server already ended (a password change, an
 * expired session): show the guest header and take a CSRF token for the new session.
 */
export async function endSession() {
  setLoggedOut();
  // The config held is the previous user's. /chat is built again on the event below, before the new
  // one is here, and fetching that may fail: empty what names their labels and defaults first.
  const config = api.getConfig();
  if (config) Object.assign(config, { label_options: [], default_label_values: [], default_sort: "" });
  // No logout or login event follows: what keeps data of that user drops it on this one.
  document.dispatchEvent(new CustomEvent("fess:auth:ended"));
  await rotateCsrf();
  // Nor does app.js fetch the config again without one.
  try {
    await api.init();
  } catch { /* the next login or logout fetches it again */ }
}

/** The signed-in user of an /auth/me answer, or null for a guest. */
function userOf(env) {
  return (env?.authenticated && env.user) || null;
}

/** True when `user`, null for a guest, is who the page holds. */
function isPageUser(user) {
  return user ? currentUser?.user_id === user.user_id : currentUser === null;
}

/**
 * True for a 403 "forbidden" without a reason, which is how a write with a stale CSRF token is
 * refused. Another refusal names its reason (e.g. chat_not_permitted).
 */
export function isCsrfRefusal(err) {
  return err?.httpStatus === 403 && err.code === "forbidden" && !err.details?.reason;
}

/**
 * Take a new CSRF token after such a refusal, unless somebody else is signed in now: then bring the
 * page to them, as recheckUser() does. The server drops the token at every login, also when the
 * same user logs in again in another tab.
 *
 * @returns {Promise<boolean>} true when the write may be sent once more
 */
export async function renewCsrfForSameUser() {
  let env;
  try {
    env = await api.get("/auth/me");
  } catch {
    return false;
  }
  if (!isPageUser(userOf(env))) {
    await recheckUser();
    return false;
  }
  // Sent again it would be refused until the password is changed, and that would end the session.
  if (env?.password_change_required) return false;
  await rotateCsrf();
  return true;
}

// Counts the logins and logouts of this tab, so that an answer about the session asked for before
// one of them is ignored.
let authGeneration = 0;
// True while a logout from the user menu is under way: the session may be gone before the header says so.
let loggingOut = false;
// The check of the signed-in user that is in flight (see recheckUser), or null.
let userCheck = null;

/** True while the page may be brought to the state of the session: not while this tab is changing it. */
function mayRecheckUser() {
  return authState !== "unknown" && !loggingOut && !passwordChangeLogout
    && !document.querySelector("#login-modal.show");
}

/**
 * The page is never reloaded, so a logout or another login in another tab, an expired session or a
 * restarted server leaves it showing a user who is no longer the session's. Ask /auth/me and, when
 * the user has changed, bring the page to that state as a login or logout here does. One check runs
 * at a time; it changes nothing when the answer cannot be had.
 *
 * @returns {Promise<void>}
 */
export function recheckUser() {
  userCheck ??= checkUser().finally(() => { userCheck = null; });
  return userCheck;
}

async function checkUser() {
  if (!mayRecheckUser()) return;
  const generation = authGeneration;
  const isOutdated = () => generation !== authGeneration || !mayRecheckUser();
  let env;
  try {
    env = await api.get("/auth/me");
  } catch {
    return;
  }
  if (isOutdated()) return;
  const user = userOf(env);
  if (isPageUser(user)) return;
  // The session has to change its password first: whatever a page asked of it would be refused and
  // would end it, under the tab that is changing the password. A guest page is left alone; a page
  // of the previous user only drops what it shows.
  const heldBack = env?.password_change_required === true;
  if (heldBack && !currentUser) return;
  await rotateCsrf();
  if (isOutdated()) return;
  // The address still holds what the previous user searched for. When they logged out from their
  // menu in another tab, leave it, as going back to such an entry does.
  if (currentUser) router.dropStaleEntry();
  // Another user took over: as in this tab, a logout comes first, so that everything a logout
  // drops goes.
  if (currentUser || !user) {
    setLoggedOut();
    const detail = { background: true, loginFollows: !!user && !heldBack, heldBack };
    document.dispatchEvent(new CustomEvent("fess:auth:logout", { detail }));
  }
  if (user && !heldBack) {
    setLoggedIn(user);
    announceLogin(user);
  }
}

function onVisibilityChange() {
  if (document.visibilityState === "visible") recheckUser();
}

function onPageShow(ev) {
  if (ev.persisted) recheckUser();
}

/** The results follow the session: make sure the header still names its user. */
function onSearchAnswered() {
  if (currentUser) recheckUser();
}

/**
 * Ask the user to log in. When SSO is served, go to the SSO login (JSP parity:
 * FessSearchAction.redirectToLogin sends the user to /sso/). Otherwise open the login
 * modal; while login is required it cannot be closed.
 */
export function promptLogin() {
  if (api.getConfig()?.features?.sso_enabled && !localLoginAsked) {
    // Carry the search the user opened: /sso/ keeps its q, num and sort (the server's
    // cookie.search.parameter.keys) and lands on it after the login, as the JSP pages did.
    const search = router.currentPath() === "/search" ? location.search : "";
    router.redirect("sso/" + search);
    return;
  }
  showLoginModal();
}

/** Open the login modal of the theme (the login of Fess's own accounts). */
function showLoginModal() {
  const modal = document.getElementById("login-modal");
  if (!modal) return;
  setLoginLocked(isLoginRequired());
  if (!window.bootstrap || !bootstrap.Modal) {
    console.warn("[fess] bootstrap not loaded; skipping modal show");
    return;
  }
  bootstrap.Modal.getOrCreateInstance(modal).show();
}

/** The identity provider's logout URL to follow after logout, or null unless it is an absolute http(s) URL. */
function ssoLogoutUrl(logoutEnv) {
  const value = logoutEnv && logoutEnv.redirect_url;
  if (typeof value !== "string") return null;
  try {
    const url = new URL(value);
    return url.protocol === "http:" || url.protocol === "https:" ? url.href : null;
  } catch {
    return null;
  }
}

/**
 * Lock the login modal (its close controls are hidden and attach() refuses hide.bs.modal)
 * or unlock it.
 */
function setLoginLocked(locked) {
  loginLocked = locked;
  document.querySelectorAll('#login-modal [data-bs-dismiss="modal"]').forEach(el => el.classList.toggle("d-none", locked));
}

function hideLoginModal() {
  if (!window.bootstrap || !bootstrap.Modal) {
    console.warn("[fess] bootstrap not loaded; skipping modal hide");
  } else {
    bootstrap.Modal.getOrCreateInstance(document.getElementById("login-modal")).hide();
  }
}

/**
 * Put the password inputs kept in the <template class="password-field">s under root into the
 * form, each right after its template. index.html keeps them out of the page until a step
 * needs them: a page with no password field is not a login page to a password manager, so it
 * does not offer saved credentials in the search boxes.
 */
function mountPasswordFields(root) {
  if (!root) return;
  root.querySelectorAll("template.password-field").forEach(tpl => {
    if (tpl.nextElementSibling && tpl.nextElementSibling.matches('input[type="password"]')) return;
    tpl.after(tpl.content.cloneNode(true));
  });
}

/** Take the password inputs mountPasswordFields() put under root out again, with what was typed in them. */
function unmountPasswordFields(root) {
  if (!root) return;
  root.querySelectorAll("template.password-field").forEach(tpl => {
    const input = tpl.nextElementSibling;
    if (input && input.matches('input[type="password"]')) input.remove();
  });
}

/**
 * Show the login step ("login") or the new-password step ("password") of #login-form.
 * Both steps are in the same form, so it stays on screen when a login switches to the
 * new-password step: a password manager takes a fetch login as successful only when the form
 * disappears, and would otherwise report a default password as weak before it can be changed.
 */
function showModalStep(step) {
  const loginStep = document.getElementById("login-step");
  const changeStep = document.getElementById("password-change-step");
  if (loginStep) loginStep.classList.toggle("d-none", step !== "login");
  if (changeStep) changeStep.classList.toggle("d-none", step !== "password");
  // Only the shown step's new-password inputs are in the form, so the hidden step's required
  // inputs do not block the submit. The login password stays during the change: it is the
  // current password a password manager pairs with the new one.
  if (step === "password") mountPasswordFields(changeStep);
  else unmountPasswordFields(changeStep);
  // The dialog is named after the step it shows.
  const modal = document.getElementById("login-modal");
  if (modal) modal.setAttribute("aria-labelledby", step === "password" ? "password-change-title" : "login-modal-title");
  // The button that had the focus went away with the login step: move to the first field of the
  // new step, which also tells a screen reader that the dialog changed.
  if (step === "password") document.getElementById("password-change-new")?.focus();
}

/** The step #login-form shows: "password" while the new-password step is shown, else "login". */
function currentModalStep() {
  const changeStep = document.getElementById("password-change-step");
  return changeStep && !changeStep.classList.contains("d-none") ? "password" : "login";
}

/**
 * Finish a login the server accepted: take the CSRF token of the new session, show the user,
 * then close the modal and announce the login, unless the password has to be changed first.
 * Shared by the password form and the passkey button.
 *
 * @param {object} env - the success envelope of /auth/login or /auth/passkey/login/verify
 * @param {{username: string, password: string}} [typed] - what the password form sent;
 *   undefined for a passkey login, which has no password to change
 */
async function finishLogin(env, typed) {
  // Server rotates the token on login. Echo whichever it returned.
  if (env.csrf_token) api.setCsrfToken(env.csrf_token);
  else await rotateCsrf();
  // Another user signs in over a session that ended under the page: as in checkUser(), a logout
  // comes first, so that everything a logout drops goes.
  if (currentUser && currentUser.user_id !== env.user?.user_id) {
    setLoggedOut();
    document.dispatchEvent(new CustomEvent("fess:auth:logout", { detail: { loginFollows: true } }));
  }
  setLoggedIn(env.user || { username: typed ? typed.username : "" });
  setLoginLocked(false);
  // JSP parity (LoginAction): a password listed in password.invalid.admin.passwords has
  // to be changed, so switch the modal to the new-password step. As on the JSP page the
  // user may leave it; the login itself already succeeded.
  if (typed && env.password_change_required === true && env.user && env.user.editable) {
    pendingPasswordChange = { username: typed.username, password: typed.password };
    pendingLoginAnnounce = { user: env.user };
    showModalStep("password");
  } else {
    hideLoginModal();
    announceLogin(env.user);
  }
}

/** The localized message for a failed POST /auth/login. */
function loginErrorMessage(e) {
  // V2ErrorCode emits lowercase snake_case wire codes ("rate_limited").
  if (e.code === "rate_limited" || e.code === "RATE_LIMITED" || e.httpStatus === 429) return t("auth.error_rate_limited");
  // 503 service_unavailable: the search engine or the LDAP directory could not be reached (or a proxy in front
  // answered 503), so the credentials were not checked and saying that they are wrong would send the user to
  // retype a right password. The message names no service, since the 503 does not tell which one failed.
  if (e.code === "service_unavailable" || e.code === "SERVICE_UNAVAILABLE" || e.httpStatus === 503) return t("error.body_503");
  return t("auth.error_invalid_credentials");
}

/** True when the server offers passkeys (features.passkey_enabled from /api/v2/ui/config). */
export function isPasskeyEnabled() {
  return api.getConfig()?.features?.passkey_enabled === true;
}

/** True when passkeys are offered and this browser can use them. */
export function isPasskeyLoginAvailable() {
  return isPasskeyEnabled() && !!window.PublicKeyCredential && !!navigator.credentials;
}

/**
 * True when a navigator.credentials call failed because the user dismissed the prompt, it timed out or
 * the user verification was not satisfied (the browser raises the same error for all three).
 */
export function isPasskeyCancel(e) {
  return !!e && (e.name === "NotAllowedError" || e.name === "AbortError");
}

/**
 * Turn the options JSON of POST /auth/passkey/login/options (binary values as Base64url) into
 * the publicKey argument of navigator.credentials.get.
 */
export function toPasskeyRequestOptions(json) {
  const { status, ...options } = json;
  options.challenge = base64urlToBuffer(options.challenge);
  options.allowCredentials = (options.allowCredentials || []).map(c => ({ ...c, id: base64urlToBuffer(c.id) }));
  return options;
}

/**
 * Turn the options JSON of POST /auth/passkey/register/options (binary values as Base64url) into
 * the publicKey argument of navigator.credentials.create.
 */
export function toPasskeyCreationOptions(json) {
  const { status, ...options } = json;
  options.challenge = base64urlToBuffer(options.challenge);
  options.user = { ...options.user, id: base64urlToBuffer(options.user.id) };
  options.excludeCredentials = (options.excludeCredentials || []).map(c => ({ ...c, id: base64urlToBuffer(c.id) }));
  return options;
}

/**
 * Turn the PublicKeyCredential navigator.credentials.create/get returned into the JSON the
 * passkey verify endpoints read: binary values as Base64url, transports inside the response.
 */
export function passkeyCredentialToJson(credential) {
  const r = credential.response;
  const response = { clientDataJSON: bufferToBase64url(r.clientDataJSON) };
  for (const key of ["attestationObject", "authenticatorData", "signature", "userHandle"]) {
    if (r[key]) response[key] = bufferToBase64url(r[key]);
  }
  if (typeof r.getTransports === "function") response.transports = r.getTransports();
  return {
    id: credential.id,
    rawId: bufferToBase64url(credential.rawId),
    type: credential.type,
    response,
    clientExtensionResults: typeof credential.getClientExtensionResults === "function" ? credential.getClientExtensionResults() : {}
  };
}

/**
 * Attempt to obtain a fresh CSRF token after a session-boundary event (e.g. logout).
 *
 * Strategy:
 *   1. If the server embeds csrf_token in the logout response body (future backend
 *      enhancement), use that value directly — zero extra round-trip.
 *   2. Fall back to GET /ui/config to rotate the token, which is what older server
 *      versions return.
 *
 * @param {object|null} logoutEnv - the parsed response envelope from /auth/logout,
 *   or null when not available. May carry a csrf_token field if the server is new.
 */
export async function rotateCsrf(logoutEnv) {
  // Prefer a token returned directly in the logout response body (no extra round-trip).
  if (logoutEnv && logoutEnv.csrf_token) {
    api.setCsrfToken(logoutEnv.csrf_token);
    return;
  }
  // Fallback: re-fetch /ui/config to get a fresh token.
  try {
    const env = await api.get("/ui/config");
    api.setCsrfToken(env.csrf_token || "");
  } catch { /* leave previous token; subsequent calls will fail loudly */ }
}

/**
 * Map a password-change error from POST /api/v2/auth/password to a localized,
 * user-facing message. Per the V2 i18n contract the server's `error.message` is
 * developer-facing English; the client localizes using the stable `error.code`
 * and the structured `error.details.reason` token (mirrors auth.js login errors).
 *
 * @param {object} err - ApiError (code/httpStatus/details) or NetworkError
 * @returns {string} a localized message safe to render via textContent
 */
export function localizePasswordError(err) {
  if (err && err.name === "NetworkError") return t("error.network");
  const code = err && err.code;
  const httpStatus = err && err.httpStatus;
  // V2ErrorCode emits lowercase snake_case wire codes ("rate_limited"); the
  // uppercase spelling is kept alongside it so the branch survives either form.
  if (code === "rate_limited" || code === "RATE_LIMITED" || httpStatus === 429) return t("auth.error_rate_limited");
  const details = (err && err.details) || {};
  const reason = details.reason;
  if (reason === "invalid_current_password") return t("profile.error_wrong_current");
  switch (reason) {
    case "errors.password_length":
      return t("profile.error_password_length", [details.min_length]);
    case "errors.password_too_long":
      return t("profile.error_password_too_long", [details.max_bytes]);
    case "errors.password_no_uppercase":
      return t("profile.error_password_no_uppercase");
    case "errors.password_no_lowercase":
      return t("profile.error_password_no_lowercase");
    case "errors.password_no_digit":
      return t("profile.error_password_no_digit");
    case "errors.password_no_special_char":
      return t("profile.error_password_no_special_char");
    case "errors.password_is_blacklisted":
      return t("profile.error_password_blacklisted");
    case "errors.blank_password":
    case "new_password_required":
    case "current_password_required":
      return t("profile.error_blank_password");
    case "password_mismatch":
      return t("profile.error_mismatch");
    case "rebuild_in_progress":
      return t("error.rebuild_in_progress");
    default:
      break;
  }
  // Fallbacks by HTTP/code when no specific reason is present. auth_required without a
  // reason means the session is gone (a wrong current password carries a reason).
  if (code === "auth_required" || code === "AUTH_REQUIRED" || httpStatus === 401) return t("flash.login_required");
  return t("error.server");
}

/**
 * True when POST /auth/password failed because the session is gone: auth_required (401)
 * without a reason. A wrong current password is auth_required too, but carries the reason
 * invalid_current_password.
 */
export function isSessionGone(err) {
  if (!err || (err.details && err.details.reason)) return false;
  return err.code === "auth_required" || err.code === "AUTH_REQUIRED" || err.httpStatus === 401;
}

/**
 * isSessionGone(), and also: the server refused the request with 403 (the session-bound CSRF token
 * of a session that has ended is checked before the login, so that is how a session that ended
 * under an open page answers) and /auth/me then says that nobody is signed in. A 403 with a
 * reason, or for a user who is still signed in, is some other refusal.
 *
 * @param {object} err - ApiError (code/httpStatus/details) or NetworkError
 * @returns {Promise<boolean>}
 */
export async function isSessionEnded(err) {
  if (isSessionGone(err)) return true;
  if (!err || err.httpStatus !== 403 || (err.details && err.details.reason)) return false;
  try {
    const env = await api.get("/auth/me");
    return !(env && env.authenticated);
  } catch {
    return false;
  }
}

/**
 * The server refused a request with password_change_required: the session was opened with a password
 * that must be changed, and serves nothing else until then. The new-password step of the login modal
 * needs the password the session was opened with, which this page holds only between the login and
 * the change (a reload, or closing the modal, forgets it). Without it the session is ended and the
 * login modal asks for a login, which leads to the new-password step again, as the login page does.
 */
export async function onPasswordChangeRequired() {
  // The new-password step is on screen: the change is what it asks for.
  if (pendingPasswordChange || passwordChangeLogout) return;
  passwordChangeLogout = true;
  // Before the first await: another request of the page may ask for a login meanwhile.
  localLoginAsked = true;
  try {
    let logoutEnv = null;
    try { logoutEnv = await api.post("/auth/logout", {}); } catch { /* the session may be gone already */ }
    await rotateCsrf(logoutEnv);
    setLoggedOut();
    document.dispatchEvent(new CustomEvent("fess:auth:logout"));
    // Only a local account is ever refused this way, so ask for its login here even when SSO is
    // served: promptLogin would leave for the identity provider without a word.
    showLoginModal();
    const err = document.getElementById("login-error");
    if (err) {
      err.textContent = t("auth.password_change_required");
      err.classList.remove("d-none");
    }
  } finally {
    passwordChangeLogout = false;
  }
}

export function attach() {
  document.addEventListener("fess:auth:password-change-required", onPasswordChangeRequired);
  // Named functions: attaching twice adds no second listener.
  document.addEventListener("visibilitychange", onVisibilityChange);
  window.addEventListener("focus", recheckUser);
  window.addEventListener("pageshow", onPageShow);
  document.addEventListener("fess:search:after", onSearchAnswered);
  // D.3: If login_link feature is disabled, immediately hide the login button
  // so it never flashes visible before probeMe() settles.
  if (!isLoginLinkEnabled()) {
    const loginBtn = document.getElementById("login-btn");
    if (loginBtn) loginBtn.classList.add("d-none");
  }

  // Login notification banner (parity login/index.jsp:25). The configured message
  // (config.notifications.login, set via admin General settings) is static, so fill
  // the slot once on attach; the modal is opened declaratively by Bootstrap.
  const notification = document.getElementById("login-notification");
  if (notification) {
    const html = (api.getConfig()?.notifications || {}).login || "";
    while (notification.firstChild) notification.removeChild(notification.firstChild);
    if (typeof html === "string" && html.trim() !== "") {
      notification.classList.remove("d-none");
      notification.appendChild(sanitizeAdminHtml(html));
    } else {
      notification.classList.add("d-none");
    }
  }

  const modal = document.getElementById("login-modal");
  const form = document.getElementById("login-form");
  const err = document.getElementById("login-error");
  if (modal) {
    // A locked modal stays open. Bootstrap's hide() gives up when hide.bs.modal is
    // prevented, which covers the backdrop, Escape and the close controls.
    modal.addEventListener("hide.bs.modal", ev => {
      if (loginLocked) ev.preventDefault();
    });
  }
  const changeErr = document.getElementById("password-change-error");
  const changeSubmit = document.getElementById("password-change-submit");
  if (modal) {
    modal.addEventListener("show.bs.modal", () => mountPasswordFields(document.getElementById("login-step")));
  }
  if (modal && form) {
    modal.addEventListener("hidden.bs.modal", () => {
      form.reset();
      if (err) {
        err.classList.add("d-none");
        err.textContent = "";
      }
      localLoginAsked = false;
      // Closing the modal abandons a pending password change and forgets the password.
      pendingPasswordChange = null;
      if (changeErr) {
        changeErr.classList.add("d-none");
        changeErr.textContent = "";
      }
      showModalStep("login");
      unmountPasswordFields(document.getElementById("login-step"));
      // The user left the new-password step without changing the password.
      if (pendingLoginAnnounce) announceLogin(pendingLoginAnnounce.user);
    });
  }
  if (form) {
    form.addEventListener("submit", ev => {
      ev.preventDefault();
      if (currentModalStep() === "password") submitPasswordChange();
      else submitLogin();
    });
  }

  async function submitLogin() {
    err.classList.add("d-none");
    err.textContent = "";
    const username = document.getElementById("login-username").value;
    const password = document.getElementById("login-password").value;
    try {
      const env = await api.post("/auth/login", { username, password });
      await finishLogin(env, { username, password });
    } catch (e) {
      err.textContent = loginErrorMessage(e);
      err.classList.remove("d-none");
    }
  }

  const passkeyBtn = document.getElementById("passkey-login-btn");
  if (passkeyBtn && isPasskeyLoginAvailable()) {
    passkeyBtn.classList.remove("d-none");
    passkeyBtn.addEventListener("click", submitPasskeyLogin);
  }

  async function submitPasskeyLogin() {
    err.classList.add("d-none");
    err.textContent = "";
    passkeyBtn.disabled = true;
    try {
      const options = await api.post("/auth/passkey/login/options", {});
      const credential = await navigator.credentials.get({ publicKey: toPasskeyRequestOptions(options) });
      const env = await api.post("/auth/passkey/login/verify", { credential: passkeyCredentialToJson(credential) });
      await finishLogin(env);
    } catch (e) {
      // The browser cannot tell a dismissed prompt from a refused user verification: say that it did not complete.
      err.textContent = isPasskeyCancel(e) ? t("auth.passkey_not_completed") : loginErrorMessage(e);
      err.classList.remove("d-none");
    } finally {
      passkeyBtn.disabled = false;
    }
  }

  async function submitPasswordChange() {
    if (!pendingPasswordChange) return;
    // The change and the login after it are still in flight: do not send them again.
    if (changeSubmit && changeSubmit.disabled) return;
    changeErr.classList.add("d-none");
    changeErr.textContent = "";
    const newPassword = document.getElementById("password-change-new").value;
    const confirmPassword = document.getElementById("password-change-confirm").value;
    if (newPassword !== confirmPassword) {
      changeErr.textContent = t("profile.error_mismatch");
      changeErr.classList.remove("d-none");
      return;
    }
    const { username, password } = pendingPasswordChange;
    if (changeSubmit) changeSubmit.disabled = true;
    try {
      let env;
      try {
        env = await api.post("/auth/password", {
          current_password: password,
          new_password: newPassword,
          confirm_password: confirmPassword
        });
      } catch (e) {
        // The session may have ended under the dialog (another tab logged it out, or it expired).
        // The change cannot be made on it, so ask for a login, which leads back to this step.
        if (await isSessionEnded(e)) {
          await rotateCsrf();
          returnToLogin(username, t("auth.password_change_required"));
          return;
        }
        changeErr.textContent = localizePasswordError(e);
        changeErr.classList.remove("d-none");
        return;
      }
      pendingPasswordChange = null;
      const held = pendingLoginAnnounce;
      pendingLoginAnnounce = null;
      if (!env.re_login_required) {
        hideLoginModal();
        announceLogin(held ? held.user : undefined);
        return;
      }
      // The server ended the session (M-3): take a token for the new session and log in
      // again with the new password.
      await rotateCsrf();
      try {
        const relogin = await api.post("/auth/login", { username, password: newPassword });
        if (relogin.csrf_token) api.setCsrfToken(relogin.csrf_token);
        else await rotateCsrf();
        setLoggedIn(relogin.user || { username });
        hideLoginModal();
        announceLogin(relogin.user);
      } catch (e) {
        returnToLogin(username, loginErrorMessage(e));
      }
    } finally {
      if (changeSubmit) changeSubmit.disabled = false;
    }
  }

  /** Leave the new-password step for the login form, as a guest, with the reason shown in it. */
  function returnToLogin(username, message) {
    pendingPasswordChange = null;
    pendingLoginAnnounce = null;
    setLoggedOut();
    // A guest again: while login is required the modal must stay open.
    setLoginLocked(isLoginRequired());
    showModalStep("login");
    document.getElementById("login-username").value = username;
    // Neither the old nor the new password stays in the form (showModalStep took the
    // new-password inputs out).
    document.getElementById("login-password").value = "";
    err.textContent = message;
    err.classList.remove("d-none");
    document.dispatchEvent(new CustomEvent("fess:auth:logout"));
  }
  return probeMe();
}
