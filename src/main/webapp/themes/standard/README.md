# Standard — Fess Reference Theme

This directory is the **canonical reference implementation** for a Fess
theme. It is bundled with the Fess WAR and ships in the RPM/DEB
packages. Activate it by setting `theme.default=standard` in the admin
UI (`/admin/theme/`) or by binding it to a virtual host.

## Layout

```
standard/
├── theme.yml             # manifest (apiVersion: fess.codelibs.org/v1)
├── index.html            # SPA shell — semantic HTML5 + Bootstrap 5
├── thumbnail.png         # shown in /admin/theme/ (≤512KB, ≤512x512)
├── assets/
│   ├── app.js            # entry point; wires the modules below together
│   ├── api.js            # centralised fetch wrapper (CSRF, envelope, SSE)
│   ├── router.js         # client-side router (pushState, data-spa links)
│   ├── auth.js           # login, logout, /auth/me probe
│   ├── search.js         # search, facets, pagination, sort, favorite; header search box
│   ├── candidates.js     # candidate dropdown controller of the header, home and advanced search boxes
│   ├── candidate-merge.js # shares that dropdown between recent searches and suggest (no DOM, no API)
│   ├── suggest.js        # suggest candidate provider
│   ├── search-history.js # recent-searches candidate provider
│   ├── advance.js        # advanced search view
│   ├── cache.js          # cached-document view (sandboxed iframe)
│   ├── chat.js           # optional RAG chat (rag_chat_enabled feature flag)
│   ├── profile.js        # profile / password change view
│   ├── help.js           # help page, rendered from help/<locale>.json
│   ├── error.js          # in-place error view
│   ├── i18n.js           # JSON bundle loader; server ui_locale, then navigator.language
│   ├── format.js         # formatting helpers and the whitelist HTML sanitizer
│   ├── markdown.js       # minimal Markdown renderer for chat answers
│   ├── theme-init.js     # sets data-bs-theme from the system light/dark setting (data-theme on <html> overrides);
│   │                     # keeps the page hidden until app.js has set it up
│   ├── logo.png          # home page logo
│   ├── logo-head.png     # header logo
│   ├── logo-head-dark.png # header logo of the dark colour scheme
│   ├── favicon.svg       # tab icon
│   ├── styles.css        # overrides on top of vendor/bootstrap/bootstrap.min.css
│   └── vendor/           # the theme's own copies of Bootstrap 5.3.9, Popper 2.11.8 and
│                         # Font Awesome Free 7.3.1 (solid + regular + v4 shims)
├── i18n/
│   └── messages.<locale>.json   # UI messages, one file per locale
├── help/
│   └── <locale>.json            # help page content, one file per locale
└── README.md
```

Both `i18n/` and `help/` carry the same 16 locales: `de`, `en`, `es`, `fr`, `hi`, `id`, `it`,
`ja`, `ko`, `nl`, `pl`, `pt-BR`, `ru`, `tr`, `zh-CN` and `zh-TW` (`SUPPORTED` in `i18n.js`).
English is the fallback for a locale that is not in the list.

## API endpoints consumed

All under `/api/v2`. See the Fess theme API reference doc for
the full schema. The wrapper in `assets/api.js` is the single source
of truth — third-party themes are encouraged to start by copying it.

| Module | Endpoints |
|---|---|
| `api.js` | `GET /ui/config` |
| `auth.js` | `GET /ui/config`, `GET /auth/me`, `POST /auth/login`, `POST /auth/logout`, `POST /auth/password` |
| `suggest.js` | `GET /suggest-words` |
| `search-history.js` | `GET /search-history` |
| `search.js` | `GET /search`, `GET /labels`, `GET /popular-words`, `GET /related-queries`, `GET /related-content`, `GET /favorites`, `POST /documents/{id}/favorite`, `GET /tags`, `PUT /tags/{id}`, `DELETE /tags/{id}`, `GET /documents/{id}/tags`, `POST /documents/{id}/tags`, `DELETE /documents/{id}/tags/{tagId}` |
| `app.js` | `GET /popular-words` |
| `cache.js` | `GET /cache/{id}` |
| `profile.js` | `POST /auth/password` |
| `chat.js` | `POST /chat/stream` (streaming SSE via fetch — see below), `DELETE /chat/sessions/{id}` |

Result links go through `go/` rather than the API, so the click is logged by the same
redirect the JSP pages use.

The home and header search boxes show one candidate list. While a box is empty it holds the
recent searches of the logged-in user. For typed text it holds the recent searches that start
with that text (`GET /search-history?q=`), then the suggestions: at most ten rows, shared as
`candidate-merge.js` describes. When both are requested at once, each is given up after one
second; a single request is waited for. The advanced search offers the suggestions only.

## Streaming chat (`/chat/stream`)

The `/api/v2/chat/stream` endpoint is **POST-only** and requires the
`X-Fess-CSRF-Token` header. The browser's native `EventSource` API only
supports GET requests and cannot attach custom headers, so it is
incompatible with this endpoint.

Use `api.sseStream(path, body, onEvent, onError)` instead:

```js
import * as api from "./api.js";

const ctrl = api.sseStream("/chat/stream", { message: "my question" }, (event) => {
  // event.type — e.g. "phase", "chunk", "sources", "done", "error"
  // event.data — JSON-parsed payload (or raw string if not valid JSON)
  if (event.type === "chunk") bubble.textContent += event.data.content ?? "";
  if (event.type === "done")    ctrl.abort(); // tidy up
}, (err) => {
  // err is ApiError (HTTP-level) or NetworkError (offline/DNS).
  console.error(err);
});

// Cancel the stream at any time:
ctrl.abort();
```

The function returns an `AbortController`. Call `.abort()` to cancel
the fetch before the server sends a final `done` event (e.g. on user
navigation or a new submission).

### Asking about one document

When chat is enabled, every result card carries an "Ask about this document" link. It opens
`chat?doc_id=<id>`, a fresh conversation about that single document: the chat page shows an
"Asking about: <title>" banner above the input, and `chat.js` sends `doc_id` (and no label
filters or `extra_queries`) with every turn, because the server keeps no document state between
requests. Clearing the banner or starting a new chat returns to normal chat. The title travels in
the history state (`router.navigate(path, { state })`), not in the URL, so a link cannot set it;
after a reload the banner falls back to the title of the first source. An unknown or forbidden
document answers HTTP 404 before the stream starts and is reported as "not available".

## Context path

Fess 15.9 and later insert `<base href="{context path}/">` right after `<head>` when they
serve `index.html`. Every URL in this theme is relative to that base (`{{themePath}}/assets/…`,
`api/v2`, `search?q=…`, `./`), so the theme works when Fess runs under a context path such as
`/fess`. `router.js` matches routes against the path below the base, and `i18n.js` and `help.js`
load their JSON relative to the module URL. Keep new URLs relative: a root-absolute URL
(`/search`) skips the context path. Fragment-only links (`#id`) would resolve against the base,
so the router keeps them on the current page.

`index.html` refers to the theme's own files as `{{themePath}}/assets/…`. Fess replaces
`{{themePath}}` with `themes/<name>` (the `name` in `theme.yml`) when it serves the page, so the
same `index.html` loads the right files under whatever name the theme is installed. Use the
placeholder for any file of the theme that `index.html` references; files loaded from JavaScript
should stay relative to the module URL (`new URL("../i18n/…", import.meta.url)`).

## CSRF

All state-changing requests echo the token returned by `/ui/config` in
the `X-Fess-CSRF-Token` HTTP header. The token rotates on login and
logout; `auth.js` re-reads it from `/ui/config` after each change (or
directly from the logout response body if the server embeds it there).
A chat request refused because the token went stale (for example after a
login in another tab) is sent once more with a new token, if `/auth/me`
still names the same user.

## XSS-safety

No dynamic data reaches the page through `innerHTML` unsanitized. Plain text is set with
`textContent` on nodes built with `document.createElement`. Server-supplied HTML — highlighted
result titles and snippets, notification messages, help sections, chat answers rendered from
Markdown — is parsed in an inert `<template>` and reduced to an allowlist of tags by the sanitizer
in `format.js` (`renderHighlightedSnippet`, `sanitizeHtml`) before it is inserted. Cached
documents are shown in a sandboxed iframe. Theme authors who copy this code should preserve
this pattern.

## Analytics

While a Google Analytics 4 or Google Tag Manager ID is set in Admin > General, Fess adds
`js/analytics.js` to the theme's entry file. It sends `search` when the theme dispatches
`fess:search:after` on `document` (the search response as `detail`), and `select_content`
when a `go/` result link is clicked. A theme that keeps these two needs no analytics code.

## Customising

1. Copy this directory and rename the copy, e.g. to `mytheme`.
2. Set `name: mytheme` in the copy's `theme.yml`, and bump its `version`.
3. Edit `assets/styles.css`, the logos in `assets/`, and `i18n/messages.*.json` as needed.
   Nothing in `index.html` names the theme directory: its references go through
   `{{themePath}}` (see [Context path](#context-path)), so the copy loads its own files.
   For a theme that keeps the Fess look, see
   [DESIGN.md](https://github.com/codelibs/fess/blob/main/DESIGN.md) for its logos and colours.
4. ZIP the directory contents (with `theme.yml` at the top level) and upload the ZIP at
   `/admin/theme/`, then make it the default theme there or bind it to a virtual host.

The reserved name `standard` must remain on this bundled directory. A ZIP of a theme named `standard`
uploaded at `/admin/theme/` replaces it, which updates the bundled theme without a new Fess release.

Until Fess 15.10 the theme was named `bootstrap`. That name stays reserved: `theme.default=bootstrap`, a
virtual host key `bootstrap` and `/themes/bootstrap/` select this theme.

## License

Apache-2.0 — same as Fess.
