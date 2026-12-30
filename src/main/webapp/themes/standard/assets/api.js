// Centralised /api/v2 client for the bootstrap theme. Owns the CSRF token
// (header name X-Fess-CSRF-Token; verified in SearchApiV2Manager.java:172),
// envelope unwrapping ({ response: { status, ...} }), and locale propagation.

// Relative to the <base href> Fess inserts, so requests reach /api/v2 under any context path.
const BASE = "api/v2";
let config = null;
let csrfToken = "";

export class ApiError extends Error {
  constructor(code, message, httpStatus, details) {
    super(message);
    this.code = code;
    this.httpStatus = httpStatus;
    this.details = details || null;
    this.name = "ApiError";
  }
}

/**
 * Thrown when the network is unreachable or the fetch itself rejects
 * (e.g. DNS failure, offline). Consumers can check `e instanceof NetworkError`
 * to surface t("error.network") instead of t("error.server").
 */
export class NetworkError extends Error {
  constructor(cause) {
    super(cause && cause.message ? cause.message : "Network error");
    this.name = "NetworkError";
    this.cause = cause;
  }
}

async function unwrap(resp) {
  let body;
  try { body = await resp.json(); } catch {
    // Not JSON: the server or a proxy in front of it answered with a page of its own (e.g. Tomcat's
    // 400 for a request line over 8 KB). The message stays empty so each caller shows its own
    // localized text for the status instead of a technical one.
    throw new ApiError(resp.ok ? "PROTOCOL" : "HTTP_ERROR", "", resp.status);
  }
  if (body && body.error === "challenge_required") {
    reloadForChallenge();
    throw new ApiError("challenge_required", body.message || "", resp.status);
  }
  const env = body && body.response;
  if (!env) throw new ApiError("PROTOCOL", "Missing response envelope", resp.status);
  if (env.status !== 0) {
    const err = env.error || {};
    notifyPasswordChangeRequired(err.code);
    throw new ApiError(err.code || "UNKNOWN", err.message || "Unknown error", resp.status, err.details);
  }
  return env;
}

/**
 * The bot challenge (experimental, bot.challenge.enabled) answers a search call that carries no pass cookie with
 * { error: "challenge_required" }. The address bar already holds the search page, so reloading lets the server serve
 * the challenge page for it. It reloads once per 10 seconds, so a browser that refuses the cookie does not loop.
 */
function reloadForChallenge() {
  try {
    const last = Number(sessionStorage.getItem("fess.challengeReload") || 0);
    if (Date.now() - last < 10000) return;
    sessionStorage.setItem("fess.challengeReload", String(Date.now()));
  } catch { /* storage is unavailable: reload anyway, once per page load */ }
  location.reload();
}

/**
 * The session was opened with a password that must be changed, and the server serves it nothing else
 * until then: tell auth.js (fess:auth:password-change-required), which asks for the change.
 */
function notifyPasswordChangeRequired(code) {
  if (code === "password_change_required") {
    document.dispatchEvent(new CustomEvent("fess:auth:password-change-required"));
  }
}

function qs(params) {
  if (!params) return "";
  const u = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v == null) continue;
    if (Array.isArray(v)) v.forEach(x => u.append(k, String(x)));
    else u.append(k, String(v));
  }
  const s = u.toString();
  return s ? "?" + s : "";
}

/**
 * The URL of /api/v2{path} with the given query parameters, for links the browser follows itself
 * (e.g. a download), relative to the <base href> like every other request.
 * @param {string} path
 * @param {object} [params] - query parameters
 */
export function url(path, params) {
  return BASE + path + qs(params);
}

/**
 * GET /api/v2{path}
 * @param {string} path
 * @param {object} [params] - query parameters
 * @param {object} [options] - additional fetch options (e.g. { signal: AbortSignal })
 */
export async function get(path, params, options) {
  const fetchOpts = {
    method: "GET",
    credentials: "same-origin",
    headers: { "Accept": "application/json" }
  };
  if (options && options.signal) fetchOpts.signal = options.signal;
  let resp;
  try {
    resp = await fetch(BASE + path + qs(params), fetchOpts);
  } catch (e) {
    if (e && e.name === "AbortError") throw e; // preserve abort so callers can silently ignore superseded requests
    throw new NetworkError(e);
  }
  return unwrap(resp);
}

export async function post(path, body) {
  let resp;
  try {
    resp = await fetch(BASE + path, {
      method: "POST",
      credentials: "same-origin",
      headers: {
        "Content-Type": "application/json",
        "Accept": "application/json",
        "X-Fess-CSRF-Token": csrfToken || ""
      },
      body: JSON.stringify(body || {})
    });
  } catch (e) {
    throw new NetworkError(e);
  }
  return unwrap(resp);
}

/**
 * PUT /api/v2{path} with a JSON body, with the same CSRF header, credentials and envelope
 * handling as post().
 * @param {string} path
 * @param {object} body
 */
export async function put(path, body) {
  let resp;
  try {
    resp = await fetch(BASE + path, {
      method: "PUT",
      credentials: "same-origin",
      headers: {
        "Content-Type": "application/json",
        "Accept": "application/json",
        "X-Fess-CSRF-Token": csrfToken || ""
      },
      body: JSON.stringify(body || {})
    });
  } catch (e) {
    throw new NetworkError(e);
  }
  return unwrap(resp);
}

/**
 * DELETE /api/v2{path}, with the same CSRF header, credentials and envelope handling as post().
 * Named del because delete is a reserved word.
 * @param {string} path
 */
export async function del(path) {
  let resp;
  try {
    resp = await fetch(BASE + path, {
      method: "DELETE",
      credentials: "same-origin",
      headers: {
        "Accept": "application/json",
        "X-Fess-CSRF-Token": csrfToken || ""
      }
    });
  } catch (e) {
    throw new NetworkError(e);
  }
  return unwrap(resp);
}

/**
 * @deprecated — use sseStream for POST-based streaming (EventSource cannot send custom headers).
 * Kept for backward compatibility; will be removed once all callers migrate to sseStream.
 */
export function sse(path, params, onMessage, onError) {
  const url = BASE + path + qs(params);
  const es = new EventSource(url, { withCredentials: true });
  es.onmessage = ev => onMessage(ev.data);
  es.onerror = err => { if (onError) onError(err); es.close(); };
  return es;
}

/**
 * Fetch-based SSE streaming over POST with CSRF.
 *
 * Required because EventSource only supports GET; the /chat/stream endpoint
 * is POST-only and requires the X-Fess-CSRF-Token header.
 *
 * The server must emit SSE-formatted text (lines of "event: ...\ndata: ...\n\n").
 * Each complete SSE frame (separated by a blank line) is parsed and dispatched
 * to onEvent as { type, data } where data is the JSON-parsed data line (or raw
 * string if not valid JSON).
 *
 * @param {string} path - path relative to /api/v2 (e.g. "/chat/stream")
 * @param {object} body - request body, JSON-serialised
 * @param {function} onEvent - called with { type: string, data: any } per SSE frame
 * @param {function} onError - called with ApiError or NetworkError on failure
 * @returns {AbortController} caller may call .abort() to cancel the stream
 */
/** Maximum SSE response buffer in bytes (1 MiB). Prevents unbounded growth when a
 *  misbehaving server or proxy buffers without emitting blank-line separators. */
const MAX_SSE_BUFFER = 1_048_576;

export function sseStream(path, body, onEvent, onError) {
  const controller = new AbortController();
  const { signal } = controller;

  (async () => {
    let resp;
    try {
      resp = await fetch(BASE + path, {
        method: "POST",
        credentials: "same-origin",
        headers: {
          "Content-Type": "application/json",
          "X-Fess-CSRF-Token": csrfToken || ""
        },
        body: JSON.stringify(body || {}),
        signal
      });
    } catch (e) {
      if (signal.aborted) return; // caller aborted — not an error
      if (onError) onError(new NetworkError(e));
      return;
    }

    if (!resp.ok) {
      // Try to parse a JSON error envelope; fall back to HTTP status.
      let code = "HTTP_ERROR";
      let message = "HTTP " + resp.status;
      let details;
      try {
        const errBody = await resp.json();
        const env = errBody && errBody.response;
        if (errBody && errBody.error === "challenge_required") {
          reloadForChallenge();
          code = "challenge_required";
          message = errBody.message || message;
        } else if (env && env.error) {
          code = env.error.code || code;
          message = env.error.message || message;
          details = env.error.details;
        }
      } catch { /* ignore parse failure */ }
      notifyPasswordChangeRequired(code);
      if (onError) onError(new ApiError(code, message, resp.status, details));
      return;
    }

    const reader = resp.body.getReader();
    const decoder = new TextDecoder("utf-8");
    let buffer = "";

    try {
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        if (buffer.length > MAX_SSE_BUFFER) {
          reader.cancel();
          if (onError) onError(new ApiError("BUFFER_OVERFLOW", "SSE buffer limit exceeded", 0));
          return;
        }
        // SSE frames are separated by blank lines (\n\n or \r\n\r\n).
        let sepIdx;
        while ((sepIdx = findFrameSep(buffer)) !== -1) {
          const frame = buffer.slice(0, sepIdx);
          buffer = buffer.slice(sepIdx + frameStepLen(buffer, sepIdx));
          if (frame.trim() === "") continue; // skip blank frames
          dispatchFrame(frame, onEvent);
        }
      }
      // Flush any incomplete multi-byte sequence held by the TextDecoder after
      // stream:true mode.  Calling decode() with no arguments (stream:false)
      // releases any bytes buffered internally and appends them to buffer.
      buffer += decoder.decode();
      // Flush any remaining partial frame (no trailing blank line).
      if (buffer.trim() !== "") dispatchFrame(buffer, onEvent);
      // D5d: Emit a synthetic terminal event so consumers can finalise after
      // a premature EOF (server closed connection without a done/error frame).
      // The normal done/error path nulls out currentStream first, making this
      // a no-op in the expected case.
      if (onEvent) onEvent({ type: "eof", data: null });
    } catch (e) {
      if (signal.aborted) return;
      if (onError) onError(new NetworkError(e));
    }
  })();

  return controller;
}

/** Find the byte-index of the first SSE frame separator (\n\n or \r\n\r\n). */
function findFrameSep(buf) {
  const idx2 = buf.indexOf("\n\n");
  const idx4 = buf.indexOf("\r\n\r\n");
  if (idx2 === -1 && idx4 === -1) return -1;
  if (idx2 === -1) return idx4;
  if (idx4 === -1) return idx2;
  return Math.min(idx2, idx4);
}

/** How many characters to skip over the separator itself. */
function frameStepLen(buf, sepIdx) {
  return buf.startsWith("\r\n\r\n", sepIdx) ? 4 : 2;
}

/** Parse a single SSE frame and call onEvent. */
function dispatchFrame(frame, onEvent) {
  // A frame of comments only (": keepalive") is no event; dispatched, it reads as an unknown one.
  if (frame.split(/\r?\n/).every((l) => l === "" || l.startsWith(":"))) return;
  let eventType = "message";
  let dataLine = "";
  for (const rawLine of frame.split(/\r?\n/)) {
    if (rawLine.startsWith("event:")) {
      eventType = rawLine.slice(6).trim();
    } else if (rawLine.startsWith("data:")) {
      // Multiple data lines within one frame are concatenated per SSE spec.
      dataLine += (dataLine ? "\n" : "") + rawLine.slice(5).trim();
    }
    // id: and retry: fields are ignored for now.
  }
  let parsedData;
  try {
    parsedData = JSON.parse(dataLine);
  } catch {
    parsedData = dataLine; // raw string fallback
  }
  if (onEvent) onEvent({ type: eventType, data: parsedData });
}

export async function init() {
  // JSP parity: ?browser_lang= on the page picks the UI language. The server resolves it
  // into ui_locale and remembers it in the session.
  const browserLang = new URLSearchParams(location.search).get("browser_lang");
  const env = await get("/ui/config", browserLang ? { browser_lang: browserLang } : undefined);
  config = env;            // entire envelope, callers read fields directly
  csrfToken = env.csrf_token || "";
}

export function getConfig() { return config; }
export function getCsrfToken() { return csrfToken; }
export function setCsrfToken(t) { csrfToken = t || ""; }

// Last-known authentication state, maintained by auth.js (probeMe / login / logout).
// Per-user features (e.g. favorites) check this to avoid 401s for guest sessions.
let authenticated = false;
export function isAuthenticated() { return authenticated; }
export function setAuthenticated(v) { authenticated = !!v; }
