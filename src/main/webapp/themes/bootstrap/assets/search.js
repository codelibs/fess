import * as api from "./api.js";
import { t, languageLabel, getLocale } from "./i18n.js";
import { escapeHtml, formatFileSize, formatDate, renderHighlightedSnippet, renderSnippetText, sanitizeAdminHtml } from "./format.js";
import { navigate } from "./router.js";

/** Guard: prevent duplicate event-listener registration on hot-reload. */
let attached = false;

/** AbortController for the most-recent in-flight search; null when idle. */
let currentSearchAbort = null;

/** AbortController for in-flight related-queries/content requests; null when idle. */
let currentRelatedAbort = null;

const state = {
  q: "",
  start: 0,
  offset: 0,            // /search `offset` of the latest response: sent back with start > 0 so deep paging stays exact
  num: 10,
  sort: "",
  lang: [],             // string[] — zero or more language codes; serialised as repeated lang= params
  sdh: "",              // similar_docs_hash for similarity search
  groupBy: "",          // "host" to group the results by host
  as: {},               // advanced-search conditions from JSP URLs: name -> [values], sent as as.<name>
  facets: {},           // field -> [values]
  fields: {},           // extra field filters (e.g. label)
  facetQueries: [],     // string[] — active ex_q clause strings from facet_views (SRCH-4)
  exQ: [],             // string[] — extra ex_q clauses forwarded from advance search (ADV-2)
  geo: { lat: "", lon: "", distance: "" }, // GEO-1: geo search state
  requestedTime: 0,     // epoch ms of the most-recent search; used in /go/ click-log URL
  highlightParams: ""   // server-supplied highlight_params string (e.g. "&hl.q=...&hl.fragsize=...")
};

/** Filetype values shown in the static filetype facet group. Matches query.facet.queries defaults. */
const FILETYPE_VALUES = [
  "html", "word", "excel", "powerpoint",
  "odt", "ods", "odp", "pdf", "txt", "others"
];

// XSS-safety: this module builds every result-card DOM node with
// document.createElement + textContent. No untrusted string is ever
// passed to innerHTML.

// Schemes a result link may use: result_link_schemes of /api/v2/ui/config, which the server
// takes from search.result.link.schemes in fess_config.properties. Without the config no
// scheme is allowed.
function allowedLinkSchemes() {
  const list = (api.getConfig() || {}).result_link_schemes;
  return Array.isArray(list) ? list : [];
}

/**
 * Return `url` only when its scheme is one of the configured result link schemes
 * (search.result.link.schemes). Any other scheme (e.g. javascript:, data:, vbscript:,
 * or a custom scheme that is not listed) returns "#" so that
 * setAttribute("href", safeHref(u)) can never inject executable content.
 */
function safeHref(url) {
  if (!url || typeof url !== "string") return "#";
  try {
    const u = new URL(url, location.href);
    if (allowedLinkSchemes().includes(u.protocol.slice(0, -1))) {
      return url;
    }
  } catch (e) {
    // URL constructor failed — treat as unsafe.
    return "#";
  }
  return "#";
}

function el(tag, opts) {
  const node = document.createElement(tag);
  if (!opts) return node;
  if (opts.className) node.className = opts.className;
  if (opts.text != null) node.textContent = opts.text;
  if (opts.attrs) for (const [k, v] of Object.entries(opts.attrs)) node.setAttribute(k, String(v));
  if (opts.dataset) for (const [k, v] of Object.entries(opts.dataset)) node.dataset[k] = String(v);
  return node;
}

// ─── Per-user tags (features.user_tag) ───────────────────────────────────────
// Every tag belongs to one user. Its id (64 hex) is what the tag API takes, its value is what
// fields.tag filters by; the theme parses neither. Hits carry { value, name, owner, mine, shared },
// the "tag" facet { value, count, label, owner, mine, shared }, the document tag API
// { id, value, name, owner, mine, shared } and GET /tags { id, value, name, shared, path_count }.
// A tag that is not the caller's own (mine is not true) reads as t("tag.shared_prefix") + name,
// so another user's tag never passes for one of the caller's.

function userTagEnabled() {
  return !!(api.getConfig()?.features?.user_tag);
}

/** The text a tag is shown with: its name, prefixed when it is not the caller's own. */
function tagLabel(tag) {
  const name = String(tag.name || tag.value || "");
  return tag.mine === true ? name : t("tag.shared_prefix") + name;
}

/**
 * value -> label of the tags seen so far (hits, tag facet, editor and panel answers), for the
 * active-filter badges. A value encodes its name and owner, so its label never goes stale.
 */
const tagLabels = new Map();

function rememberTag(tag) {
  if (tag && tag.value && (tag.name || tag.label)) {
    tagLabels.set(String(tag.value), tagLabel({ name: tag.name || tag.label, mine: tag.mine }));
  }
}

/** Remember the tag labels of a search response: the hits' tags and the tag facet's entries. */
function collectTagNames(env) {
  if (!userTagEnabled() || !env) return;
  (Array.isArray(env.data) ? env.data : []).forEach(d =>
    (Array.isArray(d && d.tags) ? d.tags : []).forEach(rememberTag));
  const field = (Array.isArray(env.facet_field) ? env.facet_field : []).find(f => f && f.name === "tag");
  ((field && field.result) || []).forEach(rememberTag);
}

/** The label of a tag value for the active-filter badge; the raw value when none was seen. */
function tagLabelOf(value) {
  return tagLabels.get(String(value)) || String(value);
}

/** The /documents/{id}/tags path of a document. */
function docTagsPath(docId) {
  return "/documents/" + encodeURIComponent(docId) + "/tags";
}

// A 403 is also how an expired CSRF token answers; logging in issues a fresh one.
function isAuthError(e) {
  return !!e && (e.code === "auth_required" || e.code === "AUTH_REQUIRED" || e.httpStatus === 401 || e.httpStatus === 403);
}

function showLoginModal() {
  if (!window.bootstrap || !bootstrap.Modal) {
    console.warn("[fess] bootstrap not loaded; skipping modal show");
  } else {
    bootstrap.Modal.getOrCreateInstance(document.getElementById("login-modal")).show();
  }
}

/**
 * The inline message for a failed tag request, or null after asking for login on 401/403.
 * A 400 or 409 carries a message meant for the user; anything else gets the generic one.
 */
function tagFailMessage(e) {
  if (isAuthError(e)) {
    showLoginModal();
    return null;
  }
  const userFacing = e && (e.code === "invalid_request" || e.code === "INVALID_REQUEST" || e.code === "conflict" ||
    e.httpStatus === 400 || e.httpStatus === 409);
  return userFacing && e.message ? e.message : t("tag.error");
}

/** A quiet inline error line, like the other inline errors of this theme; polite, not an alert. */
function buildTagError(className) {
  const node = el("div", { className: "small text-danger mt-1 d-none " + className, attrs: { "aria-live": "polite" } });
  return {
    node,
    set: msg => {
      node.textContent = msg || "";
      node.classList.toggle("d-none", !msg);
    }
  };
}

/** The note that search results follow a tag change only after the next index update. */
function buildPendingNote() {
  return el("p", { className: "small text-body-secondary mt-1 mb-0 tag-pending d-none", text: t("tag.pending"), attrs: { role: "status" } });
}

/** Narrow the current search to one tag (fields.tag), keeping the query and the other filters. */
function filterByTag(value) {
  state.fields = { ...state.fields, tag: [value] };
  state.start = 0;
  state.offset = 0;
  runSearch();
}

/** (Re-)render a card's tag chips; each one filters the search by its tag. */
function renderTagChips(container, tags) {
  while (container.firstChild) container.removeChild(container.firstChild);
  (tags || []).forEach(tag => {
    if (!tag || !tag.value) return;
    rememberTag(tag);
    const chip = el("button", {
      className: "badge rounded-pill tag-chip me-1",
      text: tagLabel(tag),
      attrs: { type: "button" }
    });
    chip.addEventListener("click", () => filterByTag(tag.value));
    container.appendChild(chip);
  });
}

/**
 * The inline tag editor of a result card (GET /documents/{id}/tags): the document's tags with a
 * remove button on the caller's own ones (DELETE /documents/{id}/tags/{tagId}), the caller's other
 * tags as buttons that add them (POST {id}), and a name input that adds a tag by name, creating
 * it when the caller has none of that name (POST {name}). Each answer re-renders the editor and
 * hands the tags to onTags so the card's chips follow. Escape calls onClose.
 *
 * @param {string} docId
 * @param {string} id - id of the editor element
 * @param {{ onTags: function(Object[]), onClose: function() }} handlers
 * @returns {{ node: HTMLElement, load: function(): Promise<void>, focus: function() }}
 */
function buildTagEditor(docId, id, handlers) {
  const node = el("div", {
    className: "tag-editor border rounded p-2 mt-1",
    attrs: { id, role: "group", "aria-label": t("tag.title"), tabindex: "-1" }
  });
  const list = el("ul", { className: "list-unstyled d-flex flex-wrap gap-1 mb-2 tag-editor-list" });
  const empty = el("p", { className: "small text-body-secondary mb-2 tag-editor-empty d-none", text: t("tag.empty") });
  const addable = el("div", {
    className: "d-flex flex-wrap gap-1 mb-2 tag-editor-addable",
    attrs: { role: "group", "aria-label": t("tag.addable") }
  });
  const form = el("form", { className: "d-flex flex-wrap align-items-center gap-1 tag-editor-form", attrs: { novalidate: "" } });
  form.appendChild(el("label", { className: "visually-hidden", text: t("tag.name"), attrs: { for: id + "-name" } }));
  const input = el("input", {
    className: "form-control form-control-sm w-auto",
    attrs: { id: id + "-name", type: "text", maxlength: "50", autocomplete: "off", placeholder: t("tag.name") }
  });
  form.appendChild(input);
  const addBtn = el("button", { className: "btn btn-sm btn-primary", text: t("tag.add_button"), attrs: { type: "submit" } });
  form.appendChild(addBtn);
  const error = buildTagError("tag-editor-error");
  const pending = buildPendingNote();
  [list, empty, addable, form, error.node, pending].forEach(n => node.appendChild(n));

  let busy = false;
  const fail = e => error.set(tagFailMessage(e));
  const focusForm = () => input.focus();

  const apply = env => {
    const tags = Array.isArray(env && env.tags) ? env.tags : [];
    renderList(tags);
    renderAddable(Array.isArray(env && env.addable) ? env.addable : []);
    handlers.onTags(tags);
  };
  // One write at a time; a success shows the pending note, since search results follow later.
  const write = async (request, btn) => {
    if (busy) return false;
    busy = true;
    if (btn) btn.disabled = true;
    error.set("");
    try {
      apply(await request());
      pending.classList.remove("d-none");
      return true;
    } catch (e) {
      fail(e);
      return false;
    } finally {
      busy = false;
      if (btn) btn.disabled = false;
    }
  };

  const renderList = tags => {
    while (list.firstChild) list.removeChild(list.firstChild);
    tags.forEach(tag => {
      if (!tag || !tag.value) return;
      const text = tagLabel(tag);
      const li = el("li", { className: "badge rounded-pill tag-chip tag-editor-item d-inline-flex align-items-center gap-1" });
      li.appendChild(el("span", { text }));
      if (tag.mine === true && tag.id) {
        const btn = el("button", {
          className: "btn-close tag-remove",
          attrs: { type: "button", "aria-label": t("tag.remove", { name: text }) }
        });
        btn.addEventListener("click", async () => {
          // The button is gone with the re-rendered list; keep focus inside the editor.
          if (await write(() => api.del(docTagsPath(docId) + "/" + encodeURIComponent(tag.id)), btn)) focusForm();
        });
        li.appendChild(btn);
      }
      list.appendChild(li);
    });
    empty.classList.toggle("d-none", list.childElementCount > 0);
  };
  const renderAddable = tags => {
    while (addable.firstChild) addable.removeChild(addable.firstChild);
    tags.forEach(tag => {
      if (!tag || !tag.id) return;
      const btn = el("button", { className: "btn btn-sm btn-outline-secondary tag-addable", attrs: { type: "button" } });
      btn.appendChild(el("i", { className: "fa fa-plus me-1", attrs: { "aria-hidden": "true" } }));
      btn.appendChild(document.createTextNode(tagLabel(tag)));
      btn.addEventListener("click", async () => {
        if (await write(() => api.post(docTagsPath(docId), { id: tag.id }), btn)) focusForm();
      });
      addable.appendChild(btn);
    });
    addable.classList.toggle("d-none", addable.childElementCount === 0);
  };

  form.addEventListener("submit", async ev => {
    ev.preventDefault();
    const name = input.value.trim();
    if (!name) return;
    if (await write(() => api.post(docTagsPath(docId), { name }), addBtn)) {
      input.value = "";
      input.focus();
    }
  });
  node.addEventListener("keydown", ev => {
    if (ev.key !== "Escape") return;
    ev.preventDefault();
    handlers.onClose();
  });

  return {
    node,
    load: async () => {
      error.set("");
      pending.classList.add("d-none");
      try {
        apply(await api.get(docTagsPath(docId)));
      } catch (e) {
        fail(e);
      }
    },
    focus: () => input.focus()
  };
}

/**
 * The tag row of a result card: the document's tags as chips and, for a logged-in user, an
 * "Add tag" toggle that opens the inline editor. Null when the feature is off or there is
 * nothing to show.
 *
 * @param {Object} d    - result document
 * @param {number} idx0 - 0-based position of the card (for element ids)
 * @returns {HTMLElement|null}
 */
function buildTagRow(d, idx0) {
  if (!userTagEnabled() || !d.doc_id) return null;
  const tags = Array.isArray(d.tags) ? d.tags : [];
  const canAdd = api.isAuthenticated();
  if (tags.length === 0 && !canAdd) return null;
  const row = el("div", { className: "tags" });
  const chips = el("span", { className: "tag-chips" });
  renderTagChips(chips, tags);
  row.appendChild(chips);
  if (!canAdd) return row;

  const editorId = "result" + idx0 + "-tag-editor";
  const toggle = el("button", {
    className: "btn btn-link btn-sm p-0 tag-add-btn d-print-none",
    attrs: { type: "button", "aria-expanded": "false" }
  });
  toggle.appendChild(el("i", { className: "fa fa-tag me-1", attrs: { "aria-hidden": "true" } }));
  toggle.appendChild(document.createTextNode(t("tag.add")));
  row.appendChild(toggle);

  let editor = null;
  const close = () => {
    if (editor) editor.node.classList.add("d-none");
    toggle.setAttribute("aria-expanded", "false");
    toggle.focus();
  };
  toggle.addEventListener("click", () => {
    if (editor && !editor.node.classList.contains("d-none")) { close(); return; }
    if (!editor) {
      editor = buildTagEditor(d.doc_id, editorId, { onTags: list => renderTagChips(chips, list), onClose: close });
      row.appendChild(editor.node);
      toggle.setAttribute("aria-controls", editorId);
    }
    editor.node.classList.remove("d-none");
    toggle.setAttribute("aria-expanded", "true");
    editor.focus();
    editor.load();
  });
  return row;
}

// ─── My tags panel ───────────────────────────────────────────────────────────
// A panel under the options bar, opened from a "My tags" item on it, that lists the caller's
// tags (GET /tags) and renames (PUT {name}), shares or unshares (PUT {shared}) and deletes
// (DELETE, after a confirmation inside the panel) them. A tag name filters the search by it.

const MY_TAGS_PANEL_ID = "my-tags-panel";

function myTagsPanelOpen() {
  const panel = document.getElementById(MY_TAGS_PANEL_ID);
  return !!panel && !panel.classList.contains("d-none");
}

/** Add the "My tags" toggle to the options bar for a logged-in user; hide the panel otherwise. */
function renderMyTagsToggle(bar) {
  if (!userTagEnabled() || !api.isAuthenticated()) {
    const panel = document.getElementById(MY_TAGS_PANEL_ID);
    if (panel) panel.classList.add("d-none");
    return;
  }
  const li = el("li", { className: "list-inline-item" });
  const toggle = el("button", {
    className: "btn btn-link btn-sm p-0 align-baseline",
    attrs: { id: "my-tags-toggle", type: "button", "aria-controls": MY_TAGS_PANEL_ID, "aria-expanded": String(myTagsPanelOpen()) }
  });
  toggle.appendChild(el("i", { className: "fa fa-tags me-1", attrs: { "aria-hidden": "true" } }));
  toggle.appendChild(document.createTextNode(t("tag.my_tags")));
  toggle.addEventListener("click", () => {
    const panel = myTagsPanel(bar);
    const open = panel.node.classList.contains("d-none");
    panel.node.classList.toggle("d-none", !open);
    toggle.setAttribute("aria-expanded", String(open));
    if (open) panel.load();
  });
  li.appendChild(toggle);
  bar.appendChild(li);
}

let myTags = null;

/** The My tags panel, built once and placed right after the options bar. */
function myTagsPanel(bar) {
  if (myTags && document.body.contains(myTags.node)) return myTags;
  const node = el("section", {
    className: "my-tags-panel card shadow-sm mb-3 d-none",
    attrs: { id: MY_TAGS_PANEL_ID, "aria-labelledby": MY_TAGS_PANEL_ID + "-title" }
  });
  const header = el("div", { className: "card-header d-flex align-items-center gap-2 py-2" });
  header.appendChild(el("i", { className: "fa fa-tags text-body-secondary", attrs: { "aria-hidden": "true" } }));
  const title = el("h2", { className: "h6 mb-0", text: t("tag.my_tags"), attrs: { id: MY_TAGS_PANEL_ID + "-title", tabindex: "-1" } });
  header.appendChild(title);
  const count = el("span", { className: "badge rounded-pill text-bg-secondary my-tags-count d-none" });
  header.appendChild(count);
  node.appendChild(header);
  const list = el("ul", { className: "list-group list-group-flush my-tags-list" });
  const empty = el("p", { className: "text-body-secondary text-center mb-0 px-3 py-4 my-tags-empty d-none" });
  empty.appendChild(el("i", { className: "fa fa-tag d-block fs-3 mb-2 opacity-50", attrs: { "aria-hidden": "true" } }));
  empty.appendChild(document.createTextNode(t("tag.my_empty")));
  const error = buildTagError("my-tags-error");
  error.node.classList.add("px-3", "py-2");
  const pending = buildPendingNote();
  pending.classList.add("px-3", "py-2");
  [list, empty, error.node, pending].forEach(n => node.appendChild(n));
  bar.after(node);

  let busy = false;
  let tags = [];

  const load = async () => {
    error.set("");
    try {
      const env = await api.get("/tags");
      tags = Array.isArray(env && env.tags) ? env.tags : [];
      render();
    } catch (e) {
      error.set(tagFailMessage(e));
    }
  };
  // One write at a time, then a fresh list (a rename gives the tag a new id and value).
  const write = async (request, showPending) => {
    if (busy) return false;
    busy = true;
    error.set("");
    try {
      await request();
      if (showPending) pending.classList.remove("d-none");
      await load();
      return true;
    } catch (e) {
      error.set(tagFailMessage(e));
      return false;
    } finally {
      busy = false;
    }
  };

  const render = () => {
    while (list.firstChild) list.removeChild(list.firstChild);
    tags.forEach((tag, i) => { if (tag && tag.id) list.appendChild(buildRow(tag, i, "view")); });
    empty.classList.toggle("d-none", list.childElementCount > 0);
    count.textContent = String(list.childElementCount);
    count.classList.toggle("d-none", list.childElementCount === 0);
  };
  const swap = (li, tag, i, mode) => {
    const next = buildRow(tag, i, mode);
    li.replaceWith(next);
    return next;
  };

  const buildRow = (tag, i, mode) => {
    const own = { ...tag, mine: true };
    const li = el("li", { className: "my-tag list-group-item d-flex flex-wrap align-items-center gap-2" });
    const rowId = MY_TAGS_PANEL_ID + "-" + i;

    if (mode === "rename") {
      const form = el("form", { className: "my-tag-rename-form", attrs: { novalidate: "" } });
      form.appendChild(el("label", { className: "visually-hidden", text: t("tag.name"), attrs: { for: rowId + "-name" } }));
      // The label stays outside the group: a hidden first child would square the input's corners.
      const group = el("div", { className: "input-group input-group-sm" });
      form.appendChild(group);
      const input = el("input", {
        className: "form-control my-tag-name-input",
        attrs: { id: rowId + "-name", type: "text", maxlength: "50", autocomplete: "off" }
      });
      input.value = String(tag.name || "");
      group.appendChild(input);
      group.appendChild(el("button", { className: "btn btn-sm btn-primary", text: t("tag.save"), attrs: { type: "submit" } }));
      const cancel = el("button", { className: "btn btn-sm btn-outline-secondary my-tag-cancel", text: t("tag.cancel"), attrs: { type: "button" } });
      cancel.addEventListener("click", () => swap(li, tag, i, "view").querySelector(".my-tag-rename").focus());
      group.appendChild(cancel);
      form.addEventListener("submit", ev => {
        ev.preventDefault();
        const name = input.value.trim();
        if (!name || name === tag.name) { cancel.click(); return; }
        // The re-rendered list drops the focused row; keep focus inside the panel.
        write(() => api.put("/tags/" + encodeURIComponent(tag.id), { name }), true).then(ok => ok && title.focus());
      });
      form.addEventListener("keydown", ev => {
        if (ev.key === "Escape") { ev.preventDefault(); cancel.click(); }
      });
      li.appendChild(form);
      return li;
    }

    const main = el("div", { className: "my-tag-main d-flex flex-wrap align-items-center column-gap-2 flex-grow-1" });
    main.appendChild(el("i", { className: "fa fa-tag text-body-secondary", attrs: { "aria-hidden": "true" } }));
    const name = el("button", { className: "btn btn-link p-0 my-tag-name fw-medium", text: tagLabel(own), attrs: { type: "button" } });
    name.addEventListener("click", () => {
      rememberTag(own);
      filterByTag(tag.value);
    });
    main.appendChild(name);
    main.appendChild(el("span", {
      className: "badge rounded-pill bg-body-tertiary text-body-secondary border fw-normal my-tag-count",
      text: t("tag.path_count", { n: Number(tag.path_count) || 0 })
    }));
    li.appendChild(main);

    if (mode === "confirm") {
      const box = el("div", {
        className: "my-tag-confirm d-flex flex-wrap align-items-center gap-2 rounded px-2 py-1 bg-danger-subtle text-danger-emphasis",
        attrs: { role: "group" }
      });
      box.appendChild(el("span", { className: "small flex-grow-1", text: t("tag.delete_confirm", { name: tagLabel(own) }) }));
      const yes = el("button", { className: "btn btn-sm btn-danger my-tag-confirm-delete", text: t("tag.delete"), attrs: { type: "button" } });
      yes.addEventListener("click", () => write(() => api.del("/tags/" + encodeURIComponent(tag.id)), true).then(ok => ok && title.focus()));
      const no = el("button", { className: "btn btn-sm btn-outline-secondary my-tag-cancel", text: t("tag.cancel"), attrs: { type: "button" } });
      no.addEventListener("click", () => swap(li, tag, i, "view").querySelector(".my-tag-delete").focus());
      box.appendChild(yes);
      box.appendChild(no);
      li.appendChild(box);
      return li;
    }

    const sw = el("div", { className: "form-check form-switch mb-0" });
    const box = el("input", {
      className: "form-check-input my-tag-shared",
      attrs: { id: rowId + "-shared", type: "checkbox", role: "switch" }
    });
    box.checked = tag.shared === true;
    box.addEventListener("change", async () => {
      const shared = box.checked;
      box.disabled = true;
      if (await write(() => api.put("/tags/" + encodeURIComponent(tag.id), { shared }), false)) {
        // Sharing keeps the tag's id, value and place in the list: refocus its switch.
        const again = document.getElementById(rowId + "-shared");
        if (again) again.focus();
      } else {
        box.checked = !shared;
        box.disabled = false;
      }
    });
    sw.appendChild(box);
    sw.appendChild(el("label", { className: "form-check-label small", text: t("tag.shared"), attrs: { for: rowId + "-shared" } }));
    li.appendChild(sw);

    // Icon buttons: the accessible name and the tooltip carry the tag's name.
    const actions = el("div", { className: "btn-group btn-group-sm my-tag-actions", attrs: { role: "group" } });
    const rename = el("button", {
      className: "btn btn-outline-secondary my-tag-rename",
      attrs: { type: "button", "aria-label": t("tag.rename_label", { name: tagLabel(own) }), title: t("tag.rename") }
    });
    rename.appendChild(el("i", { className: "fa fa-pencil-alt", attrs: { "aria-hidden": "true" } }));
    rename.addEventListener("click", () => swap(li, tag, i, "rename").querySelector(".my-tag-name-input").focus());
    actions.appendChild(rename);
    const del = el("button", {
      className: "btn btn-outline-danger my-tag-delete",
      attrs: { type: "button", "aria-label": t("tag.delete_label", { name: tagLabel(own) }), title: t("tag.delete") }
    });
    del.appendChild(el("i", { className: "fa fa-trash", attrs: { "aria-hidden": "true" } }));
    del.addEventListener("click", () => swap(li, tag, i, "confirm").querySelector(".my-tag-cancel").focus());
    actions.appendChild(del);
    li.appendChild(actions);
    return li;
  };

  myTags = {
    node,
    load: () => {
      pending.classList.add("d-none");
      return load();
    }
  };
  return myTags;
}

/**
 * Copy text to the clipboard with a fallback for non-secure contexts.
 * navigator.clipboard is undefined on plain-HTTP non-localhost origins
 * (e.g. http://host:8080), so fall back to a hidden textarea + execCommand.
 *
 * @param {string} text
 * @returns {Promise<void>}
 */
function copyToClipboard(text) {
  if (navigator.clipboard && navigator.clipboard.writeText) {
    return navigator.clipboard.writeText(text);
  }
  return new Promise((resolve, reject) => {
    try {
      const ta = document.createElement("textarea");
      ta.value = text;
      ta.className = "chat-clipboard-fallback"; // off-screen, invisible
      document.body.appendChild(ta);
      ta.focus();
      ta.select();
      const ok = document.execCommand("copy");
      document.body.removeChild(ta);
      ok ? resolve() : reject(new Error("copy command rejected"));
    } catch (e) {
      reject(e);
    }
  });
}

/**
 * Build the /go/ click-tracking URL for a result link.
 *
 * Mirrors the JSP mousedown handler in src/main/webapp/js/search.js:111-127.
 * Returns "#" only for schemes Fess never serves (javascript:, data:, vbscript:,
 * mailto:, …). File-system schemes (file/smb/smb1/storage/s3/gcs) build a /go/
 * link so GoAction's File Proxy can serve the document — the emitted href is
 * always the same-origin /go/ path, never the raw URL.
 *
 * @param {string} originalUrl - the document's url_link / url value
 * @param {string} docId       - document identifier
 * @param {string} queryId     - query identifier from the search response
 * @param {number} order       - 0-based position of the result on the page,
 *                               the same value as the link's data-order (JSP
 *                               sends searchResults.jsp's ${s.index}); GoAction
 *                               stores it as ClickLog.order
 * @param {number} rt          - requestedTime in epoch ms
 * @returns {string} the /go/ redirect URL, or "#" for unsafe schemes
 */
function buildGoUrl(originalUrl, docId, queryId, order, rt) {
  // Validate scheme — same rules as safeHref; only build /go/ for the configured schemes.
  if (safeHref(originalUrl) === "#") return "#";

  let goUrl = "go/?rt=" + encodeURIComponent(rt) +
              "&docId=" + encodeURIComponent(docId || "") +
              "&queryId=" + encodeURIComponent(queryId || "") +
              "&order=" + encodeURIComponent(order || 0);

  // Preserve the fragment from the original URL (e.g. /doc.html#section-2)
  const hashIndex = originalUrl.indexOf("#");
  if (hashIndex >= 0) {
    goUrl += "&hash=" + encodeURIComponent(originalUrl.substring(hashIndex));
  }

  return goUrl;
}

/**
 * Return the plain-text title for a result document: entities decoded and the
 * server-injected highlight markup removed. The result is the same text the
 * h3 below paints, so it is safe to use in aria-label and other text-only
 * contexts.
 *
 * @param {Object} d - result document object
 * @returns {string}
 */
function plainTitle(d) {
  // content_title is server-escaped HTML with the highlight tags spliced in, so
  // run it through the same parse path the visible title uses and the accessible
  // name cannot diverge from what is on screen. title and url are raw index
  // fields the server never escapes: parsing them would decode entities it never
  // wrote, so a title literally reading "AT&amp;T" must be left alone. The
  // branch mirrors buildResultCard()'s, down to an empty content_title falling
  // through to title.
  if (d.content_title) return renderSnippetText(d.content_title);
  return d.title || d.url || "";
}

function buildResultCard(d, queryId, order) {
  // Tag-parity with searchResults.jsp result item:
  //   li#result{n}
  //     h3.title.text-truncate > a.link[data-uri,data-id,data-order]
  //     div.body > (div.me-3 > a.link.d-none.d-sm-flex > img.thumbnail)? + div.description
  //     div.site.text-truncate > (button.url-copy-btn > i.far.fa-copy.url-copy)? + cite
  //     div.more > a
  //     div.info > date + (size) + (cache)
  // Deliberate divergence on the copy control: the JSP still emits it as a bare
  // <i aria-hidden="true">, which is absent from the accessibility tree and
  // unreachable by keyboard. This theme wraps the glyph in a real <button>, so
  // a11y wins over tag-parity for that one row.
  const cfg = api.getConfig() || {};
  const features = cfg.features || {};
  const idx0 = order - 1;

  const li = el("li", {
    attrs: { id: "result" + idx0 },
    dataset: { docId: d.doc_id || "", queryId: queryId || "" }
  });

  // Build /go/ URL so click-logging + server-side redirect work for all click types.
  const originalUrl = d.url_link || d.url || "";
  const goHref = buildGoUrl(originalUrl, d.doc_id, queryId, idx0, state.requestedTime);

  // --- h3.title > a.link ---
  // dir="auto" on the block, not the <a>: the browser takes the direction of an Arabic or Hebrew
  // title from its first strong character, and the block's alignment follows it.
  const h3 = el("h3", { className: "title text-truncate", attrs: { dir: "auto" } });
  const a = el("a", {
    className: "link",
    attrs: {
      href: goHref,
      "data-uri": safeHref(originalUrl) !== "#" ? originalUrl : "",
      "data-id": d.doc_id || "",
      "data-order": String(idx0),
      title: safeHref(originalUrl) !== "#" ? originalUrl : ""
    }
  });
  if (d.content_title) {
    a.innerHTML = renderHighlightedSnippet(d.content_title);
  } else {
    a.textContent = d.title || d.url || "";
  }
  h3.appendChild(a);
  li.appendChild(h3);

  // --- div.body > (thumbnail)? + div.description ---
  const body = el("div", { className: "body" });
  if (d.thumbnail && features.thumbnail_enabled) {
    const thumbWrap = el("div", { className: "me-3" });
    const thumbA = el("a", {
      className: "link d-none d-sm-flex",
      attrs: { href: goHref, "aria-hidden": "true", tabindex: "-1" }
    });
    const img = document.createElement("img");
    img.className = "thumbnail";
    img.setAttribute("loading", "lazy");
    img.setAttribute("alt", "");
    img.setAttribute("src",
      "thumbnail/?docId=" + encodeURIComponent(d.doc_id || "") +
      "&queryId=" + encodeURIComponent(queryId || ""));
    img.addEventListener("error", () => { thumbWrap.classList.add("d-none"); });
    thumbA.appendChild(img);
    thumbWrap.appendChild(thumbA);
    body.appendChild(thumbWrap);
  }
  const description = el("div", { className: "description", attrs: { dir: "auto" } });
  // content_description is server-escaped HTML; digest is the raw index field,
  // so escape it here to meet the contract renderHighlightedSnippet() expects.
  // Without that, a digest like "Michael Froh <msfroh@example.com>" would have
  // the address parsed as a tag and dropped.
  description.innerHTML = renderHighlightedSnippet(
    d.content_description || escapeHtml(d.digest || ""));
  body.appendChild(description);
  li.appendChild(body);

  // --- div.site.text-truncate > (copy icon)? + cite ---
  const site = el("div", { className: "site text-truncate" });
  if (features.clipboard_copy_icon) {
    const rawUrl = d.url_link || d.url || "";
    // A real <button>, not an <i> carrying role="button": the element that takes
    // focus has to be the one that carries the role and the accessible name, and
    // only a button gets keyboard activation (Enter/Space) without hand-rolling a
    // keydown handler. The previous markup also set aria-hidden="true" on the same
    // element as role/aria-label, which removed the control from the accessibility
    // tree entirely — so it was both invisible to assistive tech and unreachable by
    // keyboard. The glyph inside stays aria-hidden and keeps the url-copy /
    // url-copied classes, so each theme's existing colour rules apply unchanged.
    const copyIcon = el("i", {
      className: "far fa-copy url-copy",
      attrs: { "aria-hidden": "true" }
    });
    const copyBtn = el("button", {
      className: "url-copy-btn d-print-none",
      attrs: { type: "button", "data-clipboard-text": rawUrl, "aria-label": t("result.copy_url") + ": " + rawUrl }
    });
    copyBtn.appendChild(copyIcon);
    copyBtn.addEventListener("click", () => {
      copyToClipboard(rawUrl).then(() => {
        // JSP parity (js/search.js): swap the copy icon to a green checkmark for ~2s.
        copyIcon.classList.remove("url-copy", "far", "fa-copy");
        copyIcon.classList.add("url-copied", "fas", "fa-check");
        copyBtn.setAttribute("aria-label", t("result.copied"));
        setTimeout(() => {
          copyIcon.classList.remove("url-copied", "fas", "fa-check");
          copyIcon.classList.add("url-copy", "far", "fa-copy");
          copyBtn.setAttribute("aria-label", t("result.copy_url") + ": " + rawUrl);
        }, 2000);
      }).catch(() => { /* clipboard not available */ });
    });
    site.appendChild(copyBtn);
    // JSP has whitespace between the copy icon and the cite — keep them from touching.
    site.appendChild(document.createTextNode(" "));
  }
  site.appendChild(el("cite", { text: d.site_path || d.site || d.url || "" }));
  li.appendChild(site);

  // --- div.more > a (hidden on desktop via #result .more{display:none}) ---
  const more = el("div", { className: "more" });
  more.appendChild(el("a", {
    text: t("labels.search_result_more"),
    attrs: { href: "#result" + idx0, "aria-label": t("labels.search_result_more") + " - " + plainTitle(d) }
  }));
  li.appendChild(more);

  // --- div.info > date + (size) + (owner) + (last modifier) + (cache) + (similar) + (favorite) ---
  const info = el("div", { className: "info" });
  const dateStr = formatDate(d.last_modified || d.created);
  if (dateStr) info.appendChild(document.createTextNode(dateStr + " "));

  const appendNbspSpacer = () => {
    info.appendChild(el("div", { className: "d-sm-none" }));
    const sp = el("span", { className: "d-none d-sm-inline-block" });
    sp.appendChild(document.createTextNode(" "));
    info.appendChild(sp);
  };

  const sizeStr = formatFileSize(d.content_length, getLocale());
  if (sizeStr) {
    appendNbspSpacer();
    info.appendChild(document.createTextNode(sizeStr + " "));
  }

  // owner / last modifier (keyword fields; a multi-valued one may arrive as an array)
  const metaStr = v => (Array.isArray(v) ? v.filter(x => x != null && x !== "").join(", ") : (v == null ? "" : String(v)));
  const ownerStr = metaStr(d.owner);
  if (ownerStr) {
    appendNbspSpacer();
    info.appendChild(document.createTextNode(t("result.owner", { name: ownerStr }) + " "));
  }
  const lastModifierStr = metaStr(d.last_modifier);
  if (lastModifierStr) {
    appendNbspSpacer();
    info.appendChild(document.createTextNode(t("result.last_modifier", { name: lastModifierStr }) + " "));
  }

  // view count (JSP parity, searchResults.jsp: between the size and the cache link,
  // only while search logging is on)
  const clickCount = Number(d.click_count);
  if (features.search_log_enabled && clickCount > 0) {
    appendNbspSpacer();
    info.appendChild(document.createTextNode(t("result.click_count", { n: clickCount }) + " "));
  }

  // cache link
  if (d.has_cache === "true" || d.has_cache === true) {
    appendNbspSpacer();
    const hlParam = state.highlightParams || ("&hq=" + encodeURIComponent(state.q || ""));
    info.appendChild(el("a", {
      className: "cache d-print-none",
      text: t("result.cache"),
      attrs: { href: `cache/?docId=${encodeURIComponent(d.doc_id || "")}${hlParam}`, target: "_blank", rel: "noopener" }
    }));
  }

  // similar docs link (theme extra; same .info row)
  const simCount = Number(d.similar_docs_count);
  if (simCount > 1) {
    appendNbspSpacer();
    const simLink = el("a", {
      className: "similar d-print-none",
      text: t("result.similar", { count: simCount }),
      attrs: { href: "#" }
    });
    simLink.addEventListener("click", ev => {
      ev.preventDefault();
      state.sdh = d.similar_docs_hash || d.doc_id || "";
      state.start = 0;
      state.offset = 0;
      runSearch();
    });
    info.appendChild(simLink);
  }

  // "Ask about this document" (theme extra): opens the chat page restricted to this one
  // result. Shown only while chat is on (the same features.rag_chat_enabled flag that
  // reveals the chat nav link). The href keeps middle-click / "open in new tab" working;
  // a plain click navigates in-app and hands the title over in the history state (it is
  // display-only, so it travels there rather than in a URL anyone could craft).
  if (features.rag_chat_enabled && d.doc_id) {
    appendNbspSpacer();
    const askHref = "chat?doc_id=" + encodeURIComponent(d.doc_id);
    const askLink = el("a", {
      className: "ask-document d-print-none",
      attrs: { href: askHref }
    });
    askLink.appendChild(el("i", { className: "fa fa-robot me-1", attrs: { "aria-hidden": "true" } }));
    askLink.appendChild(document.createTextNode(t("result.ask_document")));
    askLink.setAttribute("aria-label", t("result.ask_document") + " - " + plainTitle(d));
    askLink.addEventListener("click", ev => {
      if (ev.defaultPrevented || ev.button !== 0 || ev.metaKey || ev.ctrlKey || ev.shiftKey || ev.altKey) return;
      ev.preventDefault();
      navigate(askHref, { state: { docTitle: plainTitle(d) } });
    });
    info.appendChild(askLink);
  }

  // favorite button (theme extra; same .info row). Config flag is features.user_favorite
  // (searchResults.jsp favoriteSupport / FessConfig.isUserFavorite), not features.favorite.
  // The star + favorite count are shown to EVERYONE (guests included) when the feature is on
  // — matching the legacy searchResults.jsp, which renders the star purely on ${favoriteSupport}
  // — so the count acts as a popularity / social-proof signal. Adding a favorite, however,
  // requires login: a guest click hits FavoritePostHandler's AUTH_REQUIRED gate and
  // addFavorite() opens the login modal. So gate display only on features.user_favorite; do
  // NOT add an api.isAuthenticated() check here (that would hide the count from guests).
  if (features.user_favorite) {
    // Spacer before the star (searchResults.jsp puts an &nbsp; before the favorite).
    appendNbspSpacer();
    const favBtn = el("button", {
      className: "btn btn-link btn-sm favorite-btn p-0",
      attrs: { type: "button", "aria-pressed": "false", "aria-label": t("result.favorite_add") }
    });
    const favIcon = el("i", { className: "far fa-star", attrs: { "aria-hidden": "true" } });
    favBtn.appendChild(favIcon);
    favBtn.dataset.count = String(d.favorite_count || 0);
    setFavoriteUi(favBtn, false, d.favorite_count || 0);
    info.appendChild(favBtn);
  }

  li.appendChild(info);

  // --- div.tags > chips + (add-tag toggle + inline editor)? (theme extra; features.user_tag) ---
  // Its own row rather than part of .info, which phones hide.
  const tagRow = buildTagRow(d, idx0);
  if (tagRow) li.appendChild(tagRow);
  return li;
}

/**
 * C.1: Populate the results-status banner.
 * Uses _over variant when record_count_relation !== "EQUAL_TO".
 */
function renderResultsStatus(env) {
  const statusEl = document.getElementById("results-status");
  if (!statusEl) return;
  while (statusEl.firstChild) statusEl.removeChild(statusEl.firstChild);
  const count = env.record_count || 0;
  const start = env.start_record_number || 1;
  const end   = env.end_record_number   || 0;
  const q     = state.q || "";
  const isOver = env.record_count_relation && env.record_count_relation !== "EQUAL_TO";
  // A search without a keyword (a filter-only search) has nothing to put after "for": the
  // count line then uses the wording without the query.
  const statusKey = "labels.search_result_status" + (isOver ? "_over" : "") + (q ? "" : "_no_query");
  const values = { b0: count.toLocaleString(), b1: String(start), b2: String(end), bq: q };
  t(statusKey).split(/(\{b[012q]\})/).forEach(part => {
    const m = part.match(/^\{(b[012q])\}$/);
    if (m) {
      const b = document.createElement("b");
      b.textContent = values[m[1]] != null ? values[m[1]] : "";
      statusEl.appendChild(b);
    } else if (part) {
      statusEl.appendChild(document.createTextNode(part));
    }
  });
  if (env.exec_time != null) {
    const execSec = typeof env.exec_time === "number"
      ? env.exec_time.toFixed(2)
      : (typeof env.query_time === "number" ? (env.query_time / 1000).toFixed(2) : null);
    if (execSec !== null) {
      statusEl.appendChild(document.createTextNode(" " + t("labels.search_result_time").replace("{0}", execSec)));
    }
  }
}

/**
 * C.2: Show/hide the similar-doc banner.
 */
function renderSimilarDocBanner() {
  const banner = document.getElementById("similar-doc-banner");
  if (!banner) return;
  // Clear previous content
  while (banner.firstChild) banner.removeChild(banner.firstChild);
  if (!state.sdh) {
    banner.classList.add("d-none");
    banner.classList.remove("d-flex");
    return;
  }
  banner.classList.remove("d-none");
  banner.classList.add("d-flex");
  banner.appendChild(el("span", { text: t("labels.similar_doc_result_status") }));
  const closeBtn = el("button", {
    className: "btn-close ms-2",
    attrs: { type: "button", "aria-label": t("labels.similar_doc_result_status") }
  });
  closeBtn.addEventListener("click", () => {
    state.sdh = "";
    state.start = 0;
    state.offset = 0;
    runSearch();
  });
  banner.appendChild(closeBtn);
}

/**
 * C.3: Render current-selection badge row (sort / num / lang / label).
 */
function renderCurrentFilters() {
  const ul = document.getElementById("current-filters");
  if (!ul) return;
  while (ul.firstChild) ul.removeChild(ul.firstChild);

  const cfg = api.getConfig() || {};
  const badges = [];

  // Sort
  if (state.sort) {
    const opt = (cfg.sort_options || []).find(o => o.value === state.sort);
    const name = opt ? t(opt.label_key || opt.value) : state.sort;
    badges.push({ name, targetId: "sortSearchOption" });
  }

  // Num (only show when it differs from the server's default page size)
  const defaultNum = Number(cfg.page_size_default) > 0 ? Number(cfg.page_size_default)
    : (cfg.num_options && cfg.num_options.length > 0 ? cfg.num_options[0] : 10);
  if (state.num !== Number(defaultNum)) {
    badges.push({ name: t("search.num_format", { num: state.num }), targetId: "numSearchOption" });
  }

  // Lang
  const selected = Array.isArray(state.lang) ? state.lang : (state.lang ? [state.lang] : []);
  selected.forEach(langVal => {
    const opt = (cfg.lang_options || []).find(o => o.value === langVal);
    const name = opt
      ? (t(opt.label_key || "labels.lang_" + opt.value) || opt.label || langVal)
      : langVal;
    badges.push({ name, targetId: "langSearchOption" });
  });

  // Label field filter
  (state.fields.label || []).forEach(val => {
    const opt = (cfg.label_options || []).find(o => o.value === val);
    const name = opt ? (opt.name || opt.value) : val;
    badges.push({ name, targetId: "labelSearchOption" });
  });

  if (badges.length === 0) return;

  badges.forEach(badge => {
    const li = el("li", { className: "list-inline-item" });
    const btn = el("button", {
      className: "badge bg-secondary border-0",
      text: badge.name,
      attrs: { type: "button" }
    });
    btn.classList.add("cursor-pointer");
    btn.addEventListener("click", () => {
      const target = document.getElementById(badge.targetId);
      if (target) target.focus();
    });
    li.appendChild(btn);
    ul.appendChild(li);
  });
}

/**
 * JSP parity (search.jsp always-visible options bar): populate #options-bar with
 * list-inline items showing current sort / num / lang / label (when enabled).
 * Each value badge is an <a> that toggles the #searchOptions drawer collapse
 * (JSP parity: searchResults.jsp options links open header.jsp #searchOptions).
 */
function renderOptionsBar() {
  const bar = document.getElementById("options-bar");
  if (!bar) return;
  while (bar.firstChild) bar.removeChild(bar.firstChild);

  const cfg = api.getConfig() || {};

  const makeItem = (labelText, valueText) => {
    const li = el("li", { className: "list-inline-item" });
    li.appendChild(document.createTextNode(labelText + " "));
    const a = el("a", {
      className: "badge text-bg-primary text-decoration-none",
      text: valueText,
      attrs: { href: "#searchOptions", "data-bs-toggle": "collapse" }
    });
    li.appendChild(a);
    return li;
  };

  // Sort
  const sortOpts = cfg.sort_options || [];
  let sortLabel;
  if (state.sort) {
    const found = sortOpts.find(o => o.value === state.sort);
    sortLabel = found ? t(found.label_key || found.value || "") : state.sort;
  } else {
    sortLabel = t("search.menu_score");
  }
  bar.appendChild(makeItem(t("search.menu_sort"), sortLabel));

  // Num
  const numNums = cfg.num_options && cfg.num_options.length > 0 ? cfg.num_options : [10, 20, 50];
  const numText = t("search.menu_num_format", { num: state.num || (numNums[0] || 10) });
  bar.appendChild(makeItem(t("search.menu_num"), numText));

  // Lang
  const selected = Array.isArray(state.lang) ? state.lang : (state.lang ? [state.lang] : []);
  let langText;
  if (selected.length === 0) {
    langText = t("search.all");
  } else {
    langText = selected.map(langVal => {
      const opt = (cfg.lang_options || []).find(o => o.value === langVal);
      if (opt) {
        const key = opt.label_key || ("labels.lang_" + langVal);
        const resolved = t(key);
        return (resolved !== key) ? resolved : (opt.label || langVal);
      }
      return langVal;
    }).join(", ");
  }
  bar.appendChild(makeItem(t("search.menu_lang"), langText));

  // Label (only when display_label_type is enabled)
  if (cfg.features && cfg.features.display_label_type) {
    const activeLabels = state.fields.label || [];
    let labelText;
    if (activeLabels.length === 0) {
      labelText = t("search.all");
    } else {
      labelText = activeLabels.map(val => {
        const opt = (cfg.label_options || []).find(o => o.value === val);
        return opt ? (opt.name || opt.value) : val;
      }).join(", ");
    }
    bar.appendChild(makeItem(t("search.menu_labels"), labelText));
  }

  renderMyTagsToggle(bar);
}

/**
 * Show the export menu (CSV / JSON) when the server offers it, or hide it. Each link carries the
 * current search without paging or facets: the export is the whole result set, up to the server cap.
 */
function renderExportMenu(show) {
  const wrap = document.getElementById("results-export");
  if (!wrap) return;
  const cfg = api.getConfig() || {};
  if (!show || !(cfg.features && cfg.features.search_export)) {
    wrap.classList.add("d-none");
    return;
  }
  const params = buildSearchParams();
  for (const name of ["start", "num", "offset", "facet.field", "facet.query"]) delete params[name];
  for (const format of ["csv", "json"]) {
    const link = document.getElementById("export-" + format);
    if (link) link.setAttribute("href", api.url("/documents/export", { ...params, format }));
  }
  wrap.classList.remove("d-none");
}

/**
 * Appends the results grouped by host: one item per host, holding the hits the
 * search returned for it in ranking order. The API groups the whole result set,
 * so its groups carry every hit of a host; when it answers flat (an older
 * server, or scrolling) the hits of the current page are grouped instead.
 *
 * @param {HTMLElement} list - the #results list
 * @param {Object} env - the /search response envelope
 * @param {Array} data - the hits of the page
 */
function renderHostGroups(list, env, data) {
  let groups = Array.isArray(env.groups) ? env.groups : null;
  if (!groups || groups.length === 0) {
    const byHost = new Map();
    data.forEach(d => {
      const host = String(d.host || "");
      if (!byHost.has(host)) byHost.set(host, { host, data: [] });
      byHost.get(host).data.push(d);
    });
    groups = [...byHost.values()];
  }
  let order = 0;
  groups.forEach(group => {
    const hits = Array.isArray(group.data) ? group.data : [];
    const host = String(group.host || (hits[0] && (hits[0].site_path || hits[0].site || hits[0].url)) || "");
    const item = el("li", { className: "result-group", dataset: { host } });
    item.appendChild(el("h2", {
      className: "result-group-title fs-5 fw-bold mt-4 mb-2 text-truncate",
      attrs: { dir: "auto" },
      text: host
    }));
    const sublist = el("ol", { className: "list-unstyled result-group-items" });
    hits.forEach(d => {
      order += 1;
      sublist.appendChild(buildResultCard(d, env.query_id, order));
    });
    item.appendChild(sublist);
    list.appendChild(item);
  });
}

function renderResults(env) {
  const list = document.getElementById("results");
  const meta = document.getElementById("results-meta");
  const empty = document.getElementById("empty-state");
  list.innerHTML = "";   // empty-string literal — clears children, no untrusted data
  const data = env.data || [];
  // C.2: always refresh similar-doc banner (hides when state.sdh is cleared)
  renderSimilarDocBanner();
  if (data.length === 0) {
    const dnm = document.getElementById("empty-did-not-match");
    if (dnm) {
      dnm.textContent = t("search.did_not_match", [state.q || ""]);
    }
    // A partial result with no hit (e.g. the search engine could not be reached) says nothing about
    // whether a document matches: the warning above the results is shown alone, not "did not match".
    empty.classList.toggle("d-none", !!env.partial);
    meta.textContent = "";
    const statusEl = document.getElementById("results-status");
    if (statusEl) statusEl.textContent = "";
    // ZERO-RESULT: do NOT clear related queries/content here — loadRelated() (called
    // after renderResults in runSearch) will populate them. Clearing here would race
    // against the async loadRelated and wipe its output (parity-r3 A2).
    const rpw = document.getElementById("results-popular-words");
    if (rpw) rpw.classList.add("d-none");
    renderExportMenu(false);
    // The popular words of the empty state are fetched here, when it is shown: the home view has
    // its own request, and the pages that never show this state need none.
    if (!env.partial) loadPopularWords();
    return;
  }
  empty.classList.add("d-none");
  renderExportMenu(true);
  // C.1: populate the result-status banner
  renderResultsStatus(env);
  // Load popular words for the results header slot (JSP parity: #1).
  loadResultsPopularWords();
  // #results-meta is intentionally left empty on success; status line (#results-status)
  // is the canonical count display. Error/network paths below still write to it.
  meta.textContent = "";
  // Reflect the server queryId / requestedTime into the hidden #queryId / #rt
  // fields (JSP parity: searchResults.jsp hidden inputs).
  const queryIdEl = document.getElementById("queryId");
  if (queryIdEl) queryIdEl.value = env.query_id || "";
  const rtEl = document.getElementById("rt");
  if (rtEl) rtEl.value = String(state.requestedTime || "");
  // Pass 1-based order; buildResultCard derives the 0-based data-order and
  // /go/ order from it.
  if (state.groupBy === "host") {
    renderHostGroups(list, env, data);
  } else {
    data.forEach((d, idx) => list.appendChild(buildResultCard(d, env.query_id, idx + 1)));
  }
  list.querySelectorAll("li[data-doc-id]").forEach(li => {
    const btn = li.querySelector(".favorite-btn");
    const docId = li.dataset.docId;
    if (!btn || !docId) return;
    btn.addEventListener("click", () => addFavorite(docId, btn, li.dataset.queryId || ""));
  });
  // Bulk-sync the *per-user* favorited state (solid vs outline star) for all result cards in
  // one request (Feature 5). Only logged-in users can own favorites (adding requires login),
  // so gate this on api.isAuthenticated() — a guest has nothing to sync. The star itself and
  // its count are still rendered for guests above; this only flips already-favorited stars to
  // the solid icon for the signed-in user.
  const favEnabled = !!(api.getConfig()?.features?.user_favorite) && api.isAuthenticated();
  if (favEnabled && env.query_id) syncFavorites(env.query_id);
}

/**
 * Toggle the in-flight search loading indicator (#search-loading).
 * Gives sighted users visible feedback during a /search request; cache and chat
 * already have loading states, search did not.
 */
function showSearchLoading(show) {
  const el = document.getElementById("search-loading");
  if (el) el.classList.toggle("d-none", !show);
}

/**
 * The ex_q clauses of the current filters, in request order: facet field selections
 * (label:<value>), facet query views, then the clauses that came with the URL.
 *
 * @returns {string[]}
 */
function exQClauses() {
  const clauses = [];
  for (const [field, values] of Object.entries(state.facets)) {
    (values || []).forEach(v => clauses.push(field + ":" + v));
  }
  if (Array.isArray(state.facetQueries)) clauses.push(...state.facetQueries);
  if (Array.isArray(state.exQ)) clauses.push(...state.exQ);
  return clauses;
}

/** A non-negative integer from an API value or a URL parameter; anything else is 0. */
function nonNegativeInt(v) {
  const n = Number(v);
  return Number.isSafeInteger(n) && n > 0 ? n : 0;
}

/** The `offset` to send and keep in the URL: the latest response's, and only when paging past the first page. */
function pagingOffset() {
  return state.start > 0 && state.offset > 0 ? state.offset : 0;
}

/**
 * Keep the address bar's start=, offset=, ex_q= and fields.tag= in step with state.start, the facet
 * selections and the tag filter, as the JSP paging and facet links did, so reload,
 * back/forward and a shared link land on the same page with the same filters (runFromUrl
 * reads them back). fields.tag is the only field filter kept here: it is set by the tag
 * facet, chips and the My tags panel, while the other fields.* come from the URL or default
 * labels that are deliberately not written back.
 *
 * @param {boolean} push - add a history entry (paging) instead of correcting the
 *                         current one (a filter change resetting to the first page)
 */
function syncUrlParams(push) {
  const params = new URLSearchParams(location.search);
  const sameList = (a, b) => a.length === b.length && a.every((v, i) => v === b[i]);
  const clauses = exQClauses();
  const sameExQ = sameList(params.getAll("ex_q"), clauses);
  const tags = Array.isArray(state.fields.tag) ? state.fields.tag : [];
  const sameTags = sameList(params.getAll("fields.tag"), tags);
  const offset = pagingOffset();
  const sameOffset = (params.get("offset") || "") === (offset > 0 ? String(offset) : "");
  if ((Number(params.get("start")) || 0) === state.start && sameOffset && sameExQ && sameTags) return;
  if (state.start > 0) params.set("start", String(state.start)); else params.delete("start");
  if (offset > 0) params.set("offset", String(offset)); else params.delete("offset");
  if (!sameExQ) {
    params.delete("ex_q");
    clauses.forEach(v => params.append("ex_q", v));
  }
  if (!sameTags) {
    params.delete("fields.tag");
    tags.forEach(v => params.append("fields.tag", v));
  }
  const qs = params.toString();
  const url = location.pathname + (qs ? "?" + qs : "");
  if (push) history.pushState(null, "", url); else history.replaceState(null, "", url);
}

/**
 * The /search query parameters for the current state: the query, paging, sort, language, filters
 * and the facets the sidebar renders. Shared by runSearch and the export links.
 */
function buildSearchParams() {
  const params = { q: state.q, start: state.start, num: state.num };
  // Echo the offset of the previous response so the server pages exactly (see pagingOffset).
  if (pagingOffset() > 0) params.offset = pagingOffset();
  if (state.sort) params.sort = state.sort;
  // state.lang is string[] — send as repeated lang= params (empty array → omit).
  if (Array.isArray(state.lang) && state.lang.length > 0) {
    params.lang = state.lang;
  }
  if (state.sdh) params.sdh = state.sdh;
  if (state.groupBy) params.group_by = state.groupBy;
  for (const [name, values] of Object.entries(state.as)) params["as." + name] = values;
  // Explicit field filters (state.fields: the URL, the label dropdown, the default labels)
  // become one deduplicated fields.* param per field; the API ORs the values of a field.
  // Facet selections (state.facets) are sent as ex_q clauses instead, which AND: facet
  // counts are computed within the current filters, so a facet click must narrow the
  // search (JSP parity: searchResults.jsp facet links add ex_q=label:<value>). Merging
  // them into fields.* would widen the search to "default label OR clicked label".
  const fieldSets = {};
  for (const [field, values] of Object.entries(state.fields)) {
    if (Array.isArray(values)) {
      values.forEach(v => { (fieldSets[field] = fieldSets[field] || new Set()).add(v); });
    }
  }
  for (const [field, valueSet] of Object.entries(fieldSets)) {
    valueSet.forEach(v => { (params["fields." + field] = params["fields." + field] || []).push(v); });
  }
  // Facet selections, facet query views (SRCH-4) and the URL's other ex_q clauses
  // (ADV-2, e.g. an advanced-search time range).
  const exQ = exQClauses();
  if (exQ.length > 0) params["ex_q"] = exQ;
  // GEO-1: emit geo params when all three are present
  if (state.geo && state.geo.lat !== "" && state.geo.lon !== "" && state.geo.distance !== "") {
    params["geo.location.point"] = state.geo.lat + "," + state.geo.lon;
    params["geo.location.distance"] = state.geo.distance;
  }
  // Request the same facets the JSP sidebar renders: the "label" field facet plus
  // every configured facet-query view (timestamp / size / filetype ranges). Without
  // these the API returns no facet data, so the query-view groups render empty and
  // the sidebar is effectively dead (JSP parity: query.facet.fields + .queries).
  // User tags add the "tag" field facet.
  const cfgFacet = api.getConfig() || {};
  params["facet.field"] = userTagEnabled() ? ["label", "tag"] : ["label"];
  const facetQueryValues = [];
  (cfgFacet.facet_views || []).forEach(v =>
    (v.queries || []).forEach(qy => { if (qy && qy.value) facetQueryValues.push(qy.value); }));
  if (facetQueryValues.length > 0) params["facet.query"] = facetQueryValues;
  return params;
}

/**
 * Rendering a search replaces the pager, the facet entries and the results. A keyboard user who
 * pressed one of them (Enter on Next or on a facet entry) is left with the focus on <body>: the next
 * Tab starts at the top of the page and a screen reader says nothing. The focus goes to the count
 * line, which tells what the new page holds, or to the view when there is no count line (no hits).
 * Only a focus that sat on an element the render has removed is restored: a page opened by its
 * address has the focus on <body> from the start, and moving it would make the first Tab skip the
 * skip link and the header.
 *
 * @param {Element|null} before the element that had the focus when the search started
 */
function restoreLostFocus(before) {
  if (!before || before.isConnected) return;
  const active = document.activeElement;
  if (active && active !== document.body && active !== document.documentElement) return;
  const status = document.getElementById("results-status");
  const target = status && status.textContent ? status : document.getElementById("results-view");
  if (!target) return;
  if (!target.hasAttribute("tabindex")) target.setAttribute("tabindex", "-1");
  target.focus({ preventScroll: true });
}

async function runSearch() {
  const focusBefore = document.activeElement;
  syncUrlParams(false);
  const searchPath = location.pathname;
  // Cancel any in-flight request before issuing a new one.
  if (currentSearchAbort) currentSearchAbort.abort();
  currentSearchAbort = new AbortController();
  const signal = currentSearchAbort.signal;
  // Cancel any in-flight related queries/content requests.
  if (currentRelatedAbort) currentRelatedAbort.abort();
  currentRelatedAbort = new AbortController();
  // Record the request time before the call so /go/ URLs embedded in result
  // cards carry the correct rt parameter (mirrors JSP #rt hidden field).
  state.requestedTime = Date.now();
  document.title = state.q ? t("page.search_title").replace("{0}", state.q) : "Fess";
  // Clear any stale error banner from a previous attempt and show the loading indicator.
  const prevErr = document.getElementById("search-error");
  if (prevErr) prevErr.classList.add("d-none");
  showSearchLoading(true);
  try {
    const params = buildSearchParams();
    const env = await api.get("/search", params, { signal });
    // A search request rewriter on the server (e.g. a bang such as "!g") sent this search elsewhere.
    // replace() keeps the redirecting search out of the history, so Back does not bounce.
    if (typeof env.redirect_url === "string" && /^https?:\/\//i.test(env.redirect_url)) {
      location.replace(env.redirect_url);
      return;
    }
    // Prefer the server-supplied requested_time when available (more accurate).
    if (env.requested_time) state.requestedTime = env.requested_time;
    // The latest response is authoritative for the offset; a missing or invalid one means 0.
    const prevOffset = state.offset;
    state.offset = nonNegativeInt(env.offset);
    // Follow a changed offset in the address bar, unless the user has since moved to another view.
    if (state.offset !== prevOffset && location.pathname === searchPath) syncUrlParams(false);
    // A.5: store server-supplied highlight params for cache link construction.
    state.highlightParams = (typeof env.highlight_params === "string" && env.highlight_params) ? env.highlight_params : "";
    // A.6: show/hide the warning banner above the results. JSP parity
    // (FessSearchAction.hookBefore): say so when the user's group and role permissions are
    // still loading or failed to load, since the results may then be incomplete. A timeout
    // and a failed shard are different causes; a partial result that names neither is not
    // called a timeout.
    const warningEl = document.getElementById("results-warning");
    if (warningEl) {
      const warnings = [];
      if (env.permission_state === "PENDING") warnings.push(t("errors.user_permissions_loading"));
      else if (env.permission_state === "FAILED") warnings.push(t("errors.user_permissions_unavailable"));
      if (env.partial) {
        if (env.timed_out) warnings.push(t("labels.process_time_is_exceeded"));
        if (env.shard_failed || !env.timed_out) warnings.push(t("labels.search_partially_failed"));
      }
      if (warnings.length > 0) {
        warningEl.textContent = warnings.join(" ");
        warningEl.classList.remove("d-none");
      } else {
        warningEl.classList.add("d-none");
      }
    }
    collectTagNames(env);
    renderResults(env);
    renderPagination(env);
    const labels = await loadLabels();
    renderFacets(env, labels);
    renderActiveChips();
    renderCurrentFilters();
    renderOptionsBar();
    restoreLostFocus(focusBefore);
    // Hide inline validation error box on successful results.
    const eb = document.getElementById("search-error");
    if (eb) eb.classList.add("d-none");
    // Fetch related queries and content concurrently (abortable on next search).
    loadRelated(state.q, currentRelatedAbort.signal);
    document.dispatchEvent(new CustomEvent("fess:search:after", { detail: env }));
  } catch (e) {
    if (e && e.name === "AbortError") return; // request superseded — newer request owns the UI
    const errBox = document.getElementById("search-error");
    // 400, and the refusals of an oversize request (413, 414, 431) that the server or a proxy answers
    // with a page of its own: the request is not one that can be processed.
    if (e && (e.code === "invalid_request" || e.code === "INVALID_REQUEST" || [400, 413, 414, 431].includes(e.httpStatus))) {
      if (errBox) { errBox.textContent = e.message || t("error.invalid_request"); errBox.classList.remove("d-none"); }
      else { document.getElementById("results-meta").textContent = e.message || t("error.invalid_request"); }
      return;
    }
    // Network/server/auth failures: surface in the VISIBLE banner too. Previously these wrote
    // only to the screen-reader-only #results-meta sink, so a sighted user saw nothing when a
    // search failed with a 500 or a dropped connection. Fall back to #results-meta when a
    // theme has no visible banner.
    const msg = (e && e.name === "NetworkError") ? t("error.network")
              : (e && (e.code === "auth_required" || e.code === "AUTH_REQUIRED")) ? t("error.auth_required")
              : t("error.server");
    if (errBox) { errBox.textContent = msg; errBox.classList.remove("d-none"); }
    else { const meta = document.getElementById("results-meta"); if (meta) meta.textContent = msg; }
    // The session is gone: app.js asks for login again when the site requires it.
    if (e && (e.code === "auth_required" || e.code === "AUTH_REQUIRED")) {
      document.dispatchEvent(new CustomEvent("fess:auth:required"));
    }
  } finally {
    // Only the latest request clears the spinner. If this request was superseded,
    // currentSearchAbort already points at a newer controller, so leave it running.
    if (currentSearchAbort && currentSearchAbort.signal === signal) showSearchLoading(false);
  }
}

let suggestTimer = null;
/**
 * Number of the header suggest request whose response may still be shown. Anything that makes a response
 * in flight unwanted (newer text, Escape, blur, the list closed) moves it on, and showSuggest() drops a
 * response that does not carry it: a transport may ignore an abort, so the number is checked after the await.
 */
let suggestSeq = 0;
/** Key handling of the header suggest (see bindSuggestKeys); set by attach(). */
let headerSuggestKeys = null;
/** Guard: prevent duplicate fess:route:change listener registration. */
let routeListenerAttached = false;

function renderSuggestItems(items) {
  const dropdown = document.getElementById("suggest-dropdown");
  // Clear by removing child nodes — avoids innerHTML with any dynamic string.
  while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
  items.forEach((it, i) => {
    const li = el("li", {
      className: "list-group-item",
      text: it.text || "",
      attrs: { role: "option", id: "suggest-item-" + i, "aria-selected": "false" },
      dataset: { idx: i, text: it.text || "" }
    });
    dropdown.appendChild(li);
  });
}

/**
 * @param {string} q - the trimmed query
 * @param {() => boolean} [isCurrent] - asked once the response is in; false drops the response
 */
async function showSuggest(q, isCurrent = () => true) {
  const dropdown = document.getElementById("suggest-dropdown");
  const inp = document.getElementById("query");
  if (!q || q.length < 1) {
    dropdown.classList.add("d-none");
    while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
    if (inp) inp.setAttribute("aria-expanded", "false");
    return;
  }
  const seq = ++suggestSeq;
  try {
    const suggestParams = { q, num: 10, fn: ["_default", "content", "title"] };
    if (Array.isArray(state.lang) && state.lang.length > 0) suggestParams.lang = state.lang;
    const labelFilters = (state.fields && state.fields.label) || [];
    if (labelFilters.length > 0) suggestParams.label = labelFilters;
    const env = await api.get("/suggest-words", suggestParams);
    if (seq !== suggestSeq || !isCurrent()) return;
    const items = env.suggest_words || [];
    // A new response replaces the list the arrow keys were walking: put the typed text back first.
    if (headerSuggestKeys) headerSuggestKeys.restoreSelection();
    if (items.length === 0) {
      dropdown.classList.add("d-none");
      if (inp) inp.setAttribute("aria-expanded", "false");
      return;
    }
    renderSuggestItems(items);
    dropdown.classList.remove("d-none");
    if (inp) inp.setAttribute("aria-expanded", "true");
  } catch { /* swallow — suggest is best-effort */ }
}

function hideSuggest() {
  suggestSeq++; // a response in flight must not reopen the list
  const dropdown = document.getElementById("suggest-dropdown");
  const inp = document.getElementById("query");
  dropdown.classList.add("d-none");
  if (inp) { inp.setAttribute("aria-expanded", "false"); inp.removeAttribute("aria-activedescendant"); }
  if (headerSuggestKeys) headerSuggestKeys.discardSelection();
}

/** Drop the header suggest that typing started: the debounce timer and the response of a request in flight. */
function cancelHeaderSuggest() {
  if (suggestTimer) { clearTimeout(suggestTimer); suggestTimer = null; }
  suggestSeq++;
}

/** How long after a header search the same search submitted again counts as a double submit. */
const REPEAT_SUBMIT_MS = 3000;
let lastSubmitAt = 0;

/**
 * Double-submit guard of the header search form (a double click, a held Enter): true when `query`
 * is exactly the query string of the page that is shown and a header search ran less than 3 s ago,
 * so submitting again would only push the same entry onto the history and repeat the request.
 * Any other submit (another query or option, or the same one once the page has moved on) is let through.
 *
 * The JSP page disabled the submit button for 3 s (BUTTON_DISABLE_DURATION). Here the page does not
 * reload, and a disabled default button makes the browser skip the implicit submission, so Enter in the
 * query box did nothing for 3 s after every search, whatever was typed. The button stays enabled.
 *
 * @param {string} query - the query string of the search about to run, with its leading "?"
 * @returns {boolean}
 */
export function isRepeatedSubmit(query) {
  const now = Date.now();
  if (now - lastSubmitAt < REPEAT_SUBMIT_MS && location.search === query) return true;
  lastSubmitAt = now;
  return false;
}

/**
 * Google-style arrow-key handling shared by the header suggest and attachSuggest():
 *  - ArrowDown/ArrowUp on a visible list moves the selection and writes the selected candidate
 *    into the box. Past the last (down) or before the first (up) candidate the selection goes
 *    back to "none" and the box gets the text the user had typed.
 *  - ArrowDown/ArrowUp on a hidden list opens the suggest for the text in the box (nothing is
 *    selected yet). An empty box is left to the recent-searches list.
 *  - Enter/Tab confirm the selected candidate, Escape closes the list and restores the typed text.
 *
 * The selected candidate is the `.active` item of the dropdown, whether the keys or the mouse
 * (mousemove over a candidate) selected it: whichever was used last wins. The mouse only selects;
 * it never writes into the box. `originalInput` is the box's value from before the keys first wrote
 * a candidate into it (null while they have not), and a selection that only the mouse made leaves
 * it null. Which operations put it back is decided per operation: the owner calls
 * restoreSelection() when a response replaces the list, and discardSelection() (no restore)
 * whenever the list goes away, so a hide function must call discardSelection(). Typing and blur
 * discard it here. Blur and Escape also cancel the pending suggest, so a fetch that typing started
 * does not open the list over a box that was left or for a list that was dismissed.
 *
 * @param {HTMLInputElement} input
 * @param {HTMLElement} dropdown - the list of `.list-group-item` candidates
 * @param {{
 *   open: (query: string, isCurrent: () => boolean) => Promise<void>,
 *   hide: () => void,
 *   choose: (text: string) => void,
 *   cancelPending: () => void
 * }} callbacks - open: fetch and show the suggest for `query` (drop the response when `isCurrent()` is
 *   false); hide: close the list and drop the response of a request in flight; choose: take `text` as the
 *   search; cancelPending: cancel the debounce timer and drop the response of a request in flight
 * @returns {{ restoreSelection: () => void, discardSelection: () => void }}
 */
function bindSuggestKeys(input, dropdown, { open, hide, choose, cancelPending }) {
  let originalInput = null;
  // True while the selected candidate was selected by the mouse, not by a key: only that selection
  // is dropped when the mouse leaves the list.
  let selectedByMouse = false;
  // True while a fetch started by an arrow key is in flight, so held or repeated keys do not pile up
  // requests (the same idea as attachSearchHistory's `loading`).
  let arrowFetching = false;

  const isHidden = () => dropdown.classList.contains("d-none");
  // The recent-searches entries are .list-group-item too, but their own handler owns them.
  const CANDIDATE = ".list-group-item:not(.search-history-item)";
  const items = () => Array.from(dropdown.querySelectorAll(CANDIDATE));
  const selectedItem = () => dropdown.querySelector(CANDIDATE + ".active");
  // The recent-searches list (attachSearchHistory) handles its own keys.
  const isShowingHistory = () => !isHidden() && dropdown.querySelector(".search-history-item") !== null;

  const writeInput = (value) => {
    input.value = value;
    input.setSelectionRange(value.length, value.length);
  };
  const highlight = (list, selectedIndex) => {
    list.forEach((li, i) => {
      li.classList.toggle("active", i === selectedIndex);
      li.setAttribute("aria-selected", i === selectedIndex ? "true" : "false");
    });
    if (selectedIndex >= 0) input.setAttribute("aria-activedescendant", list[selectedIndex].id);
    else input.removeAttribute("aria-activedescendant");
  };
  const discardSelection = () => {
    originalInput = null;
    selectedByMouse = false;
    if (selectedItem()) highlight(items(), -1);
  };
  // A selection only the mouse made has nothing to put back: it is just dropped.
  const restoreSelection = () => {
    if (originalInput !== null) writeInput(originalInput);
    discardSelection();
  };

  const moveSelection = (step) => {
    const list = items();
    const current = list.indexOf(selectedItem());
    const lastIndex = list.length - 1;
    const next = step > 0
      ? (current >= lastIndex ? -1 : current + 1)
      : (current === -1 ? lastIndex : current - 1);
    if (next === -1) {
      restoreSelection();
      return;
    }
    if (originalInput === null) originalInput = input.value;
    selectedByMouse = false;
    highlight(list, next);
    writeInput(list[next].textContent);
  };

  const openFromArrowKey = async (query) => {
    arrowFetching = true;
    try {
      // The response is shown only while the box still holds the text it was fetched for;
      // otherwise the debounced fetch of the newer text takes over.
      await open(query, () => input.value.trim() === query);
    } finally {
      arrowFetching = false;
    }
  };

  input.addEventListener("keydown", (ev) => {
    if (ev.defaultPrevented || isImeKey(ev) || ev.ctrlKey || ev.metaKey || ev.shiftKey) return;
    if (isShowingHistory()) return;
    const isListShown = !isHidden() && items().length > 0;
    switch (ev.key) {
      case "ArrowDown":
      case "ArrowUp": {
        if (isListShown) {
          ev.preventDefault();
          moveSelection(ev.key === "ArrowDown" ? 1 : -1);
          return;
        }
        const query = input.value.trim();
        if (query === "") return;
        ev.preventDefault();
        // Return before cancelling the debounce timer: a timer set by typing during the fetch must still run.
        if (arrowFetching) return;
        discardSelection();
        cancelPending();
        openFromArrowKey(query);
        return;
      }
      case "Enter": {
        if (!isListShown) return;
        cancelPending();
        const selected = selectedItem();
        if (!selected) {
          hide(); // the form's own submit goes on
          return;
        }
        ev.preventDefault();
        choose(selected.textContent);
        return;
      }
      case "Tab": {
        // Google-style Tab-to-accept: commit the highlighted candidate and keep the focus here.
        const selected = isListShown ? selectedItem() : null;
        if (!selected) return;
        ev.preventDefault();
        cancelPending();
        choose(selected.textContent);
        return;
      }
      case "Escape": {
        // A fetch scheduled by typing, or one already on the wire, would open the list after the Escape,
        // also when no list is shown yet.
        cancelPending();
        // Without a list there is nothing of ours to close: the key is left to the browser.
        if (!isListShown) return;
        // type=search clears the box on Escape unless the key is prevented.
        ev.preventDefault();
        restoreSelection();
        hide();
        return;
      }
    }
  });
  // The mouse selects only while it moves: a list that is redrawn under a resting pointer
  // (mouseover/mouseenter would fire then) does not select what happens to be below it.
  dropdown.addEventListener("mousemove", (ev) => {
    if (isShowingHistory() || !(ev.target instanceof Element)) return;
    const candidate = ev.target.closest(CANDIDATE);
    if (!candidate || candidate === selectedItem()) return;
    selectedByMouse = true;
    highlight(items(), items().indexOf(candidate));
  });
  // Leaving the list drops a selection the mouse made; one made with the keys stays.
  dropdown.addEventListener("mouseleave", () => {
    if (!selectedByMouse) return;
    selectedByMouse = false;
    highlight(items(), -1);
  });
  // Typing and leaving the box keep what is in the box: the text is the user's, or the candidate
  // left in place like Google does. blur discards at once and cancels the pending suggest; the lists
  // close on their own delay.
  input.addEventListener("input", discardSelection);
  input.addEventListener("blur", () => {
    discardSelection();
    cancelPending();
  });

  return { restoreSelection, discardSelection };
}

/**
 * ADV-4: Reusable suggest wiring — attach autocomplete to any text input and dropdown list.
 * Calls /suggest-words with the same shape as showSuggest; renders with createElement/textContent only.
 *
 * @param {HTMLInputElement} input    - the text field to attach to
 * @param {HTMLElement}      dropdown - a <ul> that will be populated with <li> suggestions
 * @param {{ lang?: string[] | { length: number }, submitOnSelect?: boolean }} [opts] - options;
 *   opts.lang can be a getter; opts.submitOnSelect (opt-in) dispatches a submit event on the
 *   input's form after selection — matches default-JSP suggestor.js and the results-page header
 *   suggest (search.js mousedown handler).  Advanced search does NOT set this flag so it stays
 *   fill-only (other fields would be empty on premature submit).
 */
export function attachSuggest(input, dropdown, opts = {}) {
  if (!input || !dropdown) return;
  let timer = null;
  // Number of the request whose response may still be shown (see suggestSeq of the header).
  let seq = 0;
  const cancelPending = () => {
    clearTimeout(timer);
    timer = null;
    seq++;
  };
  const clear = () => {
    seq++; // a response in flight must not reopen the list
    while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
    dropdown.classList.add("d-none");
    input.setAttribute("aria-expanded", "false");
    input.removeAttribute("aria-activedescendant");
    keys.discardSelection();
  };
  const choose = (text) => {
    input.value = text;
    clear();
    // submitOnSelect: opt-in flag — submit the form after filling the input, matching
    // default-JSP suggestor.js and the results-page header suggest behavior.
    // Advanced search does not pass this flag and keeps the fill-only path.
    if (opts.submitOnSelect) {
      const form = input.form || input.closest("form");
      if (form) { form.dispatchEvent(new Event("submit")); }
      return;
    }
    input.focus();
  };
  const render = async (q, isCurrent = () => true) => {
    if (!q || q.length < 1) { clear(); return; }
    const mySeq = ++seq;
    try {
      const params = { q, num: 10, fn: ["_default", "content", "title"] };
      const lang = typeof opts.lang === "function" ? opts.lang() : opts.lang;
      if (Array.isArray(lang) && lang.length > 0) params.lang = lang;
      const env = await api.get("/suggest-words", params);
      if (mySeq !== seq || !isCurrent()) return;
      const items = env.suggest_words || [];
      // A new response replaces the list the arrow keys were walking: put the typed text back first.
      keys.restoreSelection();
      while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
      if (items.length === 0) { clear(); return; }
      items.forEach((it, i) => {
        const li = document.createElement("li");
        li.className = "list-group-item";
        li.setAttribute("role", "option");
        li.setAttribute("aria-selected", "false");
        li.id = input.id + "-suggest-" + i;
        li.textContent = it.text || "";
        li.addEventListener("mousedown", (e) => { e.preventDefault(); choose(it.text || ""); });
        dropdown.appendChild(li);
      });
      dropdown.classList.remove("d-none");
      input.setAttribute("aria-expanded", "true");
    } catch { /* best-effort */ }
  };
  input.addEventListener("input", () => {
    cancelPending();
    const v = input.value.trim();
    // An emptied box closes the list at once: waiting for the debounce would leave the old
    // candidates on screen for the arrow keys to walk (an empty box belongs to the recent-searches list).
    if (v === "") { clear(); return; }
    timer = setTimeout(() => render(v), 150);
  });
  input.addEventListener("blur", () => setTimeout(clear, 120));
  const keys = bindSuggestKeys(input, dropdown, {
    open: render,
    hide: clear,
    choose,
    cancelPending,
  });
}

/** The search URL that re-runs a /search-history entry, with the parameter names runFromUrl() reads. */
function searchHistoryUrl(entry) {
  const params = new URLSearchParams();
  params.set("q", entry.q);
  for (const [name, values] of Object.entries(entry.fields || {})) {
    (values || []).forEach(v => params.append("fields." + name, v));
  }
  (entry.ex_q || []).forEach(v => params.append("ex_q", v));
  if (entry.sort) params.set("sort", entry.sort);
  (entry.lang || []).forEach(v => params.append("lang", v));
  return "search?" + params.toString();
}

/** A one-line summary of a /search-history entry's conditions; "" when it has none. */
function searchHistorySummary(entry) {
  const parts = [];
  Object.values(entry.fields || {}).forEach(values => parts.push(...(values || [])));
  parts.push(...(entry.ex_q || []));
  if (entry.sort) {
    const opt = ((api.getConfig() || {}).sort_options || []).find(o => o.value === entry.sort);
    parts.push(opt && opt.label_key ? t(opt.label_key) : entry.sort);
  }
  (entry.lang || []).forEach(v => parts.push(languageLabel(v)));
  return parts.join(", ");
}

/**
 * True for a key event that belongs to an input method editor: while a composition is
 * open the arrow keys pick a candidate and Enter commits the text, so the suggest and
 * recent-searches lists must not act on them. Safari reports isComposing=false on the
 * Enter that ends a composition but still sets keyCode 229.
 *
 * @param {KeyboardEvent} ev
 * @returns {boolean}
 */
function isImeKey(ev) {
  return ev.isComposing || ev.keyCode === 229;
}

/**
 * Show the logged-in user's recent searches (GET /search-history) in a search box's suggest
 * dropdown when the user clicks the empty box or presses ArrowDown in it, and re-run the chosen
 * one with its conditions through the router. Focus alone does not open the list, so the home
 * view's autofocus and other programmatic focus stay quiet. Keyboard handling
 * (ArrowUp/ArrowDown/Enter/Escape), blur-to-close and the ARIA attributes mirror the header
 * suggest. Typing closes the list so the normal suggest takes over. The request is made only
 * when features.search_history is on and the user is logged in; an empty list or a failed
 * request leaves the dropdown closed. The header suggest keyboard handler stands aside while
 * the dropdown holds history entries (.search-history-item).
 *
 * @param {HTMLInputElement} input    - the search box
 * @param {HTMLElement}      dropdown - the box's suggest <ul role="listbox">
 */
export function attachSearchHistory(input, dropdown) {
  if (!input || !dropdown) return;
  let entries = [];
  let index = -1;
  let loading = false;
  const items = () => dropdown.querySelectorAll(".search-history-item");
  // The entries in the dropdown are the state: a suggest render replaces them, and
  // hideSuggest() only hides them.
  const isOpen = () => items().length > 0 && !dropdown.classList.contains("d-none");
  const close = () => {
    if (!dropdown.querySelector(".search-history-heading, .search-history-item")) return;
    while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
    dropdown.classList.add("d-none");
    input.setAttribute("aria-expanded", "false");
    input.removeAttribute("aria-activedescendant");
    entries = [];
    index = -1;
  };
  const choose = (entry) => {
    close();
    navigate(searchHistoryUrl(entry));
  };
  const render = () => {
    while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
    // The heading is not a .list-group-item (the header suggest handlers treat those as
    // choosable), so it has no display:block to suppress the <li> bullet: list-unstyled does.
    dropdown.appendChild(el("li", {
      className: "search-history-heading list-unstyled px-3 py-1 small text-body-secondary",
      text: t("search_history.title"),
      attrs: { role: "presentation" }
    }));
    entries.forEach((entry, i) => {
      const li = el("li", {
        className: "list-group-item search-history-item",
        attrs: { role: "option", id: input.id + "-history-" + i, "aria-selected": "false" }
      });
      li.appendChild(el("span", { className: "search-history-query", text: entry.q }));
      const summary = searchHistorySummary(entry);
      if (summary) {
        li.appendChild(el("small", { className: "search-history-conditions text-body-secondary ms-2", text: summary }));
      }
      // stopPropagation keeps the header dropdown's own mousedown handler (which submits the
      // header form with the item text) from running for a history entry.
      li.addEventListener("mousedown", e => { e.preventDefault(); e.stopPropagation(); choose(entry); });
      dropdown.appendChild(li);
    });
    dropdown.classList.remove("d-none");
    input.setAttribute("aria-expanded", "true");
    input.removeAttribute("aria-activedescendant");
    index = -1;
  };
  const open = async () => {
    if (loading || isOpen() || input.value.trim() !== "") return;
    if (!api.getConfig()?.features?.search_history || !api.isAuthenticated()) return;
    loading = true;
    let data;
    try {
      data = (await api.get("/search-history")).data;
    } catch {
      return; // best-effort, like suggest: no error banner
    } finally {
      loading = false;
    }
    if (!Array.isArray(data) || data.length === 0) return;
    // The user may have typed or left the box while the request was in flight.
    if (document.activeElement !== input || input.value.trim() !== "") return;
    entries = data;
    render();
  };
  input.addEventListener("click", open);
  input.addEventListener("input", close);
  input.addEventListener("keydown", ev => {
    if (isImeKey(ev)) return;
    if (!isOpen()) {
      // ArrowDown in the empty box opens the list, unless the suggest already took the key.
      if (ev.key === "ArrowDown" && !ev.defaultPrevented && input.value.trim() === "") {
        ev.preventDefault();
        open();
      }
      return;
    }
    const list = items();
    if (ev.key === "ArrowDown") {
      ev.preventDefault();
      index = index >= list.length - 1 ? 0 : index + 1;
    } else if (ev.key === "ArrowUp") {
      ev.preventDefault();
      index = index <= 0 ? list.length - 1 : index - 1;
    } else if (ev.key === "Enter" && index >= 0) {
      ev.preventDefault();
      choose(entries[index]);
      return;
    } else if (ev.key === "Escape") {
      close();
      return;
    } else {
      return;
    }
    list.forEach((it, i) => {
      const active = i === index;
      it.classList.toggle("active", active);
      it.setAttribute("aria-selected", active ? "true" : "false");
    });
    input.setAttribute("aria-activedescendant", list[index].id);
  });
  input.addEventListener("blur", () => setTimeout(() => { if (document.activeElement !== input) close(); }, 150));
}

/**
 * H.4: Subscribe once to the fess:route:change event so that navigating away
 * from the search view (/, /search, /index) cancels any pending suggest timer
 * and collapses the dropdown.  The guard prevents double-registration if
 * attach() is ever called a second time (the `attached` flag above normally
 * stops that, but the guard is cheap insurance).
 */
function ensureRouteListener() {
  if (routeListenerAttached) return;
  routeListenerAttached = true;
  document.addEventListener("fess:route:change", (e) => {
    const path = (e.detail?.path || "").replace(/\/+$/, "") || "/";
    const inSearch = path === "/" || path === "/search" || path === "/index";
    if (!inSearch) {
      cancelHeaderSuggest();
      const dropdown = document.getElementById("suggest-dropdown");
      if (dropdown) dropdown.classList.add("d-none");
    }
  });
}

// ─── Phase 3: Search option selects ──────────────────────────────────────────

/**
 * Task 3.1 — Populate the sort <select> from api config sort_options.
 * Uses fess_label-compatible keys directly as i18n keys (no mapping needed).
 */
function renderSortOptions() {
  const sel = document.getElementById("sortSearchOption");
  if (!sel) return;
  while (sel.firstChild) sel.removeChild(sel.firstChild);
  const cfg = api.getConfig() || {};
  const rawOpts = cfg.sort_options && cfg.sort_options.length > 0
    ? cfg.sort_options
    : [{ value: "score.desc", label_key: "labels.search_result_sort_score_desc" }];
  // JSP parity (searchOptions.jsp): a single empty-value placeholder heads the
  // sort list, followed by the real sort options. The server's sort_options
  // already supplies a leading value="" entry (labelled "Score"); drop it before
  // prepending the placeholder so the list does not show a duplicate empty
  // option + "Score"/"スコア順" pair.
  const body = (rawOpts.length > 0 && (rawOpts[0].value == null || rawOpts[0].value === ""))
    ? rawOpts.slice(1)
    : rawOpts;
  const opts = [
    { value: "", label_key: "labels.advance_search_sort_default" },
    ...body,
  ];
  for (const o of opts) {
    const opt = document.createElement("option");
    opt.value = o.value != null ? o.value : "";
    opt.textContent = t(o.label_key || o.value || "");
    sel.appendChild(opt);
  }
  sel.value = state.sort || "";
}

/**
 * Task 3.2 — Populate the num <select> from api config num_options.
 */
function renderNumOptions() {
  const sel = document.getElementById("numSearchOption");
  if (!sel) return;
  while (sel.firstChild) sel.removeChild(sel.firstChild);
  const cfg = api.getConfig() || {};
  const nums = cfg.num_options && cfg.num_options.length > 0
    ? cfg.num_options
    : [10, 20, 50];
  for (const n of nums) {
    const opt = document.createElement("option");
    opt.value = String(n);
    opt.textContent = t("search.num_format", { num: n });
    sel.appendChild(opt);
  }
  sel.value = String(state.num || 10);
}

/**
 * Task 3.3 — Populate the lang <select multiple> from api config lang_options.
 * Parity with JSP: the lang select is multi-select so users can choose several
 * languages simultaneously. state.lang is string[] and is serialised as repeated
 * lang= query parameters.
 */
function renderLangOptions() {
  const sel = document.getElementById("langSearchOption");
  if (!sel) return;
  while (sel.firstChild) sel.removeChild(sel.firstChild);

  // Promote to multi-select with a visible size.
  sel.setAttribute("multiple", "");
  sel.setAttribute("size", "4");

  const cfg = api.getConfig() || {};
  const langs = cfg.lang_options || [];

  const selected = Array.isArray(state.lang) ? state.lang : (state.lang ? [state.lang] : []);

  // C.15: the server already prepends an "all" sentinel (value="all" or value="").
  // Add our own "All Languages" option only when the server does NOT provide one.
  const serverHasAll = langs.some(l => l.value === "all" || l.value === "" || l.value == null);
  if (!serverHasAll) {
    const allOpt = document.createElement("option");
    allOpt.value = "";
    allOpt.textContent = t("labels.searchoptions_all_langs");
    allOpt.selected = selected.length === 0;
    sel.appendChild(allOpt);
  }

  for (const lang of langs) {
    const rawVal = lang.value != null ? lang.value : "";
    // Treat server's "all" sentinel as the empty-state — map to value="" so it
    // behaves the same as our locally-added "All Languages" option.
    const optVal = rawVal === "all" ? "" : rawVal;
    const opt = document.createElement("option");
    opt.value = optVal;
    if (rawVal === "all" || rawVal === "") {
      opt.textContent = t("labels.searchoptions_all_langs");
      opt.selected = selected.length === 0;
    } else {
      opt.textContent = languageLabel(rawVal, lang.label || rawVal || "");
      opt.selected = selected.includes(optVal);
    }
    sel.appendChild(opt);
  }
}

/**
 * Task 3.4 — Build the label filter dropdown (checkbox list) using createElement only.
 * label_options: [{ value, name }] from api config.
 */
function renderLabelOptions() {
  // Parity with searchOptions.jsp label fieldset: a multi-select #labelSearchOption
  // shown only when display_label_type is enabled and label options exist.
  const sel = document.getElementById("labelSearchOption");
  const fieldset = document.getElementById("labelSearchOptionFieldset");
  if (!sel) return;
  const cfg = api.getConfig() || {};
  const labelOpts = cfg.label_options || [];
  const show = !!(cfg.features && cfg.features.display_label_type) && labelOpts.length > 0;
  if (fieldset) fieldset.classList.toggle("d-none", !show);
  while (sel.firstChild) sel.removeChild(sel.firstChild);
  if (!show) return;

  const selected = state.fields.label || [];
  for (const lo of labelOpts) {
    const opt = document.createElement("option");
    opt.value = lo.value != null ? lo.value : "";
    opt.textContent = lo.name || lo.value || "";
    opt.selected = selected.includes(opt.value);
    sel.appendChild(opt);
  }
}

/**
 * (Re-)initialise all search option selects from config. Safe to call multiple times.
 * Listeners are attached once in attach(); this only repopulates the options.
 */
function renderSearchOptions() {
  renderSortOptions();
  renderNumOptions();
  renderLangOptions();
  renderLabelOptions();
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * Trigger a fresh search with the current state without registering additional
 * event listeners. Safe to call from app.js after auth changes.
 */
export function refresh() {
  runSearch();
}

/**
 * C.16: Keep header and home search inputs in sync.
 * Call with the new query value whenever a view transition changes the canonical query.
 */
function syncSearchInputs(q) {
  const header = document.getElementById("query");
  const home   = document.getElementById("contentQuery");
  if (header) header.value = q;
  if (home)   home.value   = q;
}

/**
 * A.8: Read URL search parameters into state and run a fresh search.
 * Called by app.js on every route dispatch (including popstate / back-forward)
 * so the results always reflect the current URL.
 */
export function runFromUrl() {
  const params = new URLSearchParams(location.search);
  const q = params.get("q");
  state.q = q || "";
  state.start = Number(params.get("start")) || 0;
  state.offset = nonNegativeInt(params.get("offset"));
  // JSP parity (SearchAction, session attribute resultsPerPage): an explicit num is
  // remembered for this tab; a URL without one uses the remembered or default size.
  const numVal = Number(params.get("num"));
  if (numVal > 0) {
    state.num = numVal;
    rememberNum(numVal);
  } else {
    state.num = initialNum();
  }
  state.sort = params.get("sort") || "";
  // C.16: sync both inputs to reflect the URL query.
  syncSearchInputs(state.q);
  // GEO-1: hydrate geo state from URL params
  const geoPoint = params.get("geo.location.point") || "";
  const geoDistance = params.get("geo.location.distance") || "";
  if (geoPoint && geoDistance) {
    const [lat, lon] = geoPoint.split(",");
    state.geo = { lat: (lat || "").trim(), lon: (lon || "").trim(), distance: geoDistance.trim() };
    const latEl = document.getElementById("geo-lat"); if (latEl) latEl.value = state.geo.lat;
    const lonEl = document.getElementById("geo-lon"); if (lonEl) lonEl.value = state.geo.lon;
    const distEl = document.getElementById("geo-distance"); if (distEl) distEl.value = state.geo.distance;
  } else { state.geo = { lat: "", lon: "", distance: "" }; }
  // ADV-2: hydrate lang / fields.* / ex_q from URL (forwarded by advance search submit)
  state.lang = params.getAll("lang").filter(v => v !== "");
  // Facet selections (sidebar label facets and facet query views) travel in the URL as
  // ex_q clauses (see syncUrlParams), so every navigation re-derives them from the URL;
  // a URL without them (e.g. a search-options submit) clears them.
  state.facets = {};
  state.facetQueries = [];
  // The similar-docs hash (sdh) is merged into the request. The SPA keeps it in memory,
  // but JSP result and paging links carry it in the URL, so take it from there and clear
  // it when the URL has none.
  state.sdh = params.get("sdh") || "";
  // Group by host when the URL asks for it; any other value means a flat list.
  state.groupBy = params.get("group_by") === "host" ? "host" : "";
  state.fields = {};
  // Advanced-search conditions (as.q, as.epq, ...) arrive in URLs made by the JSP pages;
  // pass them to the API unchanged.
  state.as = {};
  for (const [key, value] of params.entries()) {
    if (value === "") continue;
    if (key.startsWith("fields.")) {
      const field = key.slice("fields.".length);
      (state.fields[field] = state.fields[field] || []).push(value);
    } else if (key.startsWith("as.")) {
      const name = key.slice("as.".length);
      (state.as[name] = state.as[name] || []).push(value);
    }
  }
  // Sort each ex_q clause back into the store its facet group reads, so the group shows it
  // active and a click removes it; any other clause (e.g. from advanced search) is kept as is.
  const facetQueryValues = new Set();
  ((api.getConfig() || {}).facet_views || []).forEach(v =>
    (v.queries || []).forEach(qy => { if (qy && qy.value) facetQueryValues.add(qy.value); }));
  state.exQ = [];
  for (const v of new Set(params.getAll("ex_q"))) {
    if (v === "") continue;
    if (v.startsWith("label:") && v.length > "label:".length) {
      (state.facets.label = state.facets.label || []).push(v.slice("label:".length));
    } else if (facetQueryValues.has(v)) {
      state.facetQueries.push(v);
    } else {
      state.exQ.push(v);
    }
  }
  // Run a search when a keyword OR any active filter is present in the URL (label /
  // other fields, geo, or ex_q). The classic JSP theme issues the request for
  // filter-only URLs such as /search?fields.label=foo, so mirror that here instead
  // of bailing on an empty keyword. sort/num/lang are query modifiers, not a search
  // on their own. Hydrating state above before this check also sets state.q to "" for
  // a filter-only URL, so a previous keyword can't leak into the next search:
  // runSearch() reads state.q, and the option-drawer Search button omits an empty q.
  const hasFields = Object.keys(state.fields).length > 0;
  const hasGeo = !!(state.geo.lat && state.geo.lon && state.geo.distance);
  const hasExQ = exQClauses().length > 0;
  // JSP parity (SearchRequestParams.hasConditionQuery): these advanced-search conditions
  // are a search on their own; as.occt only narrows one.
  const hasConditions = ["q", "epq", "oq", "nq", "timestamp", "sitesearch", "filetype"]
    .some(name => (state.as[name] || []).length > 0);
  if (!state.q && !hasFields && !hasGeo && !hasExQ && !hasConditions) {
    // A blank query with no conditions (e.g. a sort/num/lang-only URL such as
    // /search?num=10) is not a search. JSP parity: SearchAction.doSearch() redirects
    // such requests to the top page via redirectToRoot(), so mirror that here. Without
    // this, the results view keeps showing the PREVIOUS query's results, because the
    // results DOM is re-rendered only when runSearch() runs and neither showView() nor
    // clearSearchState() clears it. Use replace: true so the empty /search entry does
    // not linger in history (matching the server-side redirect).
    navigate("./", { replace: true });
    return;
  }
  const cfg = api.getConfig();
  if (cfg) {
    // JSP parity (FessSearchAction.buildFormParams): apply the user's default labels when
    // the URL has no fields.label, and the default sort when it names no sort. This runs
    // after the empty-search check, so the defaults never turn an empty URL into a search.
    if (!params.has("fields.label") && Array.isArray(cfg.default_label_values) && cfg.default_label_values.length > 0) {
      state.fields.label = [...cfg.default_label_values];
    }
    if (!state.sort && cfg.default_sort) state.sort = cfg.default_sort;
    // Re-sync the search-options drawer selects (sort / num / lang / label) to the
    // freshly hydrated state. attach() renders them only once, so without this a
    // navigation (link click, back/forward, facet submit) would leave the selects
    // showing stale values. That matters now that the selects are applied on the
    // Search button: a stale displayed value would otherwise be written back into the
    // URL on the next submit, silently reverting the user's actual sort/num/lang.
    // Guarded on config so the option lists exist before we re-render them.
    renderSearchOptions();
  }
  runSearch();
}

function ensureOsddLink() {
  const cfg = api.getConfig();
  // JSP parity (osddLink): emit the link only when the server serves the OpenSearch
  // description document (OsddHelper#hasOpenSearchFile).
  if (!cfg || !(cfg.features || {}).osdd_link) return;
  if (document.querySelector('link[rel="search"]')) return;
  const link = document.createElement("link");
  link.setAttribute("rel", "search");
  link.setAttribute("type", "application/opensearchdescription+xml");
  link.setAttribute("title", cfg.site_name || "Fess");
  link.setAttribute("href", "osdd");
  document.head.appendChild(link);
}

export function attach() {
  // Called from both main() (to wire the header form early) and the results route;
  // the second call is expected and idempotent, so return quietly (no warning noise).
  if (attached) {
    return;
  }
  attached = true;
  ensureOsddLink();
  ensureRouteListener(); // H.4: cancel suggest timer when navigating away
  const form = document.getElementById("search-form");
  const input = document.getElementById("query");
  const dropdown = document.getElementById("suggest-dropdown");
  if (form) {
    form.addEventListener("submit", ev => {
      ev.preventDefault();
      const q = input.value.trim();
      // A new query from the header search box starts a fresh search, so any facet
      // filters applied to the previous query are reset (they no longer apply).
      state.facets = {};
      state.fields = {};
      state.facetQueries = [];
      // A fetch that typing scheduled just before Enter would open the list over the results.
      cancelHeaderSuggest();
      hideSuggest();
      // C.16: keep home-search-input in sync when submitting from the header
      syncSearchInputs(q);
      // Reflect the query in the address bar: build the /search URL from the new
      // query, carrying over current options (num/sort/lang/geo) while dropping the
      // previous query's page offset and facet/field filters, then navigate().
      // navigate() pushes history and runFromUrl() runs the search, so the URL's q=
      // param always matches what was searched (and back/forward works).
      const params = new URLSearchParams(location.search);
      if (q) params.set("q", q); else params.delete("q");
      params.delete("start");
      params.delete("offset");
      for (const key of [...params.keys()]) {
        // JSP parity (header.jsp): the header form holds neither the similar-docs hash nor
        // advanced-search conditions, so a new query drops them.
        if (key.startsWith("fields.") || key.startsWith("as.") || key === "ex_q" || key === "sdh") params.delete(key);
      }
      // JSP parity: apply the current sort / num / lang drawer selections rather
      // than only carrying over the previous URL values, so a manual change to these
      // selects takes effect when the header Search button is pressed (the selects no
      // longer auto-run a search on change). Guarded on config so the selects are
      // populated before we read them.
      if (api.getConfig()) {
        const sortSel = document.getElementById("sortSearchOption");
        if (sortSel) { if (sortSel.value) params.set("sort", sortSel.value); else params.delete("sort"); }
        const numSel = document.getElementById("numSearchOption");
        // Unlike sort, the num select has no empty placeholder option, so its value is always
        // present; there is no empty case to delete here.
        if (numSel && numSel.value) params.set("num", numSel.value);
        const langSel = document.getElementById("langSearchOption");
        if (langSel) {
          params.delete("lang");
          Array.from(langSel.selectedOptions).map(o => o.value).filter(Boolean).forEach(v => params.append("lang", v));
        }
        // The drawer's labels ride along too: on the JSP page they sit inside the header form.
        const labelSel = document.getElementById("labelSearchOption");
        if (labelSel) Array.from(labelSel.selectedOptions).map(o => o.value).filter(Boolean).forEach(v => params.append("fields.label", v));
      }
      // JSP parity: a double submit of the same search within 3 s runs once.
      const query = "?" + params.toString();
      if (isRepeatedSubmit(query)) return;
      navigate("search" + query);
    });
  }
  // Search-options "Clear" button (searchOptions.jsp #searchOptionsClearButton):
  // reset the drawer option controls (num/sort/lang/label + geo) to their defaults.
  // JSP parity: this is a purely visual reset — it does NOT re-run the search.
  // The reset values are applied on the next Search-button press, matching searchOptions.jsp
  // whose Clear button only resets the select indices and never submits the form. (The geo
  // inputs are cleared visually here too; the geo filter is dropped only when the drawer's own
  // Search button is pressed and reads the now-empty inputs. A header-form submit instead
  // preserves the geo params already in the URL, matching the JSP theme whose header form
  // carries geo forward via hidden inputs.)
  const optClearBtn = document.getElementById("searchOptionsClearButton");
  if (optClearBtn) {
    optClearBtn.addEventListener("click", () => {
      resetOptionsDOM();
    });
  }
  // Search-options drawer "Search" button. It is form="search-form" (the header form),
  // but on the home view the header form is hidden and the query lives in #contentQuery,
  // so a plain submit does nothing. Build the search URL from the active query + drawer
  // options and navigate — works from both the home and results views.
  const optSearchBtn = document.querySelector('#searchOptions button[type="submit"]');
  if (optSearchBtn) {
    optSearchBtn.addEventListener("click", ev => {
      ev.preventDefault();
      const homeActive = !document.getElementById("home-view")?.hasAttribute("hidden");
      const qInput = homeActive ? document.getElementById("contentQuery") : document.getElementById("query");
      const q = ((qInput && qInput.value) || "").trim();
      const params = new URLSearchParams();
      if (q) params.set("q", q);
      const sortSel = document.getElementById("sortSearchOption");
      if (sortSel && sortSel.value) params.set("sort", sortSel.value);
      const numSel = document.getElementById("numSearchOption");
      if (numSel && numSel.value) params.set("num", numSel.value);
      const langSel = document.getElementById("langSearchOption");
      if (langSel) Array.from(langSel.selectedOptions).map(o => o.value).filter(Boolean).forEach(v => params.append("lang", v));
      const labelSel = document.getElementById("labelSearchOption");
      if (labelSel) Array.from(labelSel.selectedOptions).map(o => o.value).filter(Boolean).forEach(v => params.append("fields.label", v));
      // Geo filter (migrated into the drawer): include only when all three inputs
      // are set, matching the geo.location.point/distance pair runSearch() emits.
      const geoLat = (document.getElementById("geo-lat")?.value || "").trim();
      const geoLon = (document.getElementById("geo-lon")?.value || "").trim();
      const geoDist = (document.getElementById("geo-distance")?.value || "").trim();
      if (geoLat && geoLon && geoDist) {
        params.set("geo.location.point", geoLat + "," + geoLon);
        params.set("geo.location.distance", geoDist);
      }
      // The drawer changes how the results are shown, not what they were narrowed to: keep the
      // URL's ex_q clauses (sidebar facet selections and advanced-search conditions) so that
      // changing the sort does not silently drop a selected label. Only a new query from the
      // header form starts over without them.
      // The tag filter of the facet, the result chips and the My tags panel is kept for the same reason.
      const current = new URLSearchParams(location.search);
      current.getAll("ex_q").forEach(v => params.append("ex_q", v));
      current.getAll("fields.tag").forEach(v => params.append("fields.tag", v));
      navigate("search?" + params.toString());
    });
  }
  if (input) {
    input.addEventListener("input", () => {
      cancelHeaderSuggest();
      const v = input.value.trim();
      // See attachSuggest: an emptied box closes the list at once.
      if (v === "") { hideSuggest(); return; }
      suggestTimer = setTimeout(() => showSuggest(v), 150);
    });
    if (dropdown) {
      headerSuggestKeys = bindSuggestKeys(input, dropdown, {
        open: showSuggest,
        hide: hideSuggest,
        choose: (text) => {
          input.value = text;
          hideSuggest();
          form.dispatchEvent(new Event("submit"));
        },
        cancelPending: cancelHeaderSuggest,
      });
    }
    input.addEventListener("blur", () => setTimeout(hideSuggest, 150));
  }
  if (dropdown) {
    dropdown.addEventListener("mousedown", ev => {
      const li = ev.target.closest(".list-group-item");
      if (!li) return;
      ev.preventDefault();
      if (input) input.value = li.dataset.text;
      hideSuggest();
      form.dispatchEvent(new Event("submit"));
    });
  }
  // Recent searches of the logged-in user, shown in the same dropdown while #query is empty.
  attachSearchHistory(input, dropdown);
  // Geo filter apply/clear is handled by the drawer's main Search / Clear buttons
  // (geo inputs were migrated into #searchOptions); no separate geo buttons.

  // JSP parity: the sort / num / lang drawer selects do NOT auto-run a search on
  // change. The default JSP search screen only applies these options when a Search button
  // is pressed, so changing a select here is a no-op until the user submits — either via
  // the header form (#search-form, which reads these selects in its submit handler above)
  // or the drawer's own Search button (#searchOptions button[type="submit"], wired above).
  // Re-introducing a `change -> runSearch()` handler here would resurrect the reported bug
  // where results changed before the Search button was pressed.

  // Populate search option selects once config is available.
  // api.init() is awaited by app.js before attach() is called, so getConfig()
  // should already be populated, but guard against timing edge cases.
  if (api.getConfig()) {
    renderSearchOptions();
  }

  // A.8: URL-driven search is handled by runFromUrl() called from app.js route
  // handlers on every dispatch (including popstate). attach() only wires DOM
  // listeners and populates the input once — it no longer triggers a search itself.
  const urlQ = new URLSearchParams(location.search).get("q");
  if (urlQ && input) { input.value = urlQ; state.q = urlQ; }
}

/**
 * (Re-)render search option dropdowns. Call this after api.init() completes
 * if attach() ran before config was available.
 */
export function initSearchOptions() {
  renderSearchOptions();
}

async function loadLabels() {
  try {
    const env = await api.get("/labels");
    return env.labels || [];
  } catch { return []; }
}

/**
 * Build a generic facet group for field-value facets (label, tag, dynamic fields).
 * Each entry click toggles the value in state[store][fieldKey]: state.facets (sent as
 * ex_q clauses) by default, or state.fields (sent as fields.* params) for the tag facet.
 */
function buildFacetGroup(title, entries, fieldKey, store = "facets") {
  // Tag-parity with searchResults.jsp facet group:
  //   ul.list-group.mb-2 > li.list-group-item.text-uppercase(title)
  //                      + li.list-group-item > a > span.badge.rounded-pill.text-bg-secondary.float-end
  const ul = el("ul", { className: "list-group mb-2" });
  ul.appendChild(el("li", { className: "list-group-item text-uppercase", text: title }));
  entries.forEach(entry => {
    const active = (state[store][fieldKey] || []).includes(entry.value);
    const li = el("li", { className: "list-group-item" + (active ? " active" : "") });
    const a = el("a", { attrs: { href: "#" } });
    a.appendChild(document.createTextNode(entry.labelText + " "));
    if (entry.count != null) {
      a.appendChild(el("span", { className: "badge rounded-pill text-bg-secondary float-end", text: String(entry.count) }));
    }
    a.addEventListener("click", ev => {
      ev.preventDefault();
      state[store][fieldKey] = state[store][fieldKey] || [];
      const arr = state[store][fieldKey];
      const idx = arr.indexOf(entry.value);
      if (idx >= 0) arr.splice(idx, 1); else arr.push(entry.value);
      state.start = 0;
      state.offset = 0;
      runSearch();
    });
    li.appendChild(a);
    ul.appendChild(li);
  });
  return ul;
}

/**
 * Render server-driven facet query views (SRCH-4).
 * Consumes cfg.facet_views (group/query definitions) and env.facet_query (counts),
 * zero-suppresses entries with no results, and toggles selections in state.facetQueries.
 *
 * @param {Element} body - the facet-body container element
 * @param {Object} env  - the search response envelope
 */
function renderFacetQueryViews(body, env) {
  const cfg = api.getConfig() || {};
  const views = cfg.facet_views || [];
  const countByValue = {};
  (env.facet_query || []).forEach(fq => { countByValue[fq.value] = fq.count; });
  // Distinguish "no counts were sent" from "the count is 0": under rank fusion (and
  // whenever facetResponse is null) the v2 API omits facet_query entirely, so
  // countByValue is empty. A `> 0` filter would then drop every option and collapse the
  // group to a bare header. hasOwnProperty (not a truthiness test — a real count of 0 is
  // falsy) tells the two apart: when every option carries a count we suppress the zero
  // ones and show badges; when counts are absent we fall back to the full, count-free,
  // still-clickable list with no badges.
  const hasCountsFor = queries =>
    queries.length > 0 && queries.every(qy => Object.prototype.hasOwnProperty.call(countByValue, qy.value));
  views.forEach(view => {
    const groupTitleKey = view.group_name || "";
    const title = groupTitleKey.startsWith("labels.") ? t(groupTitleKey) : groupTitleKey;
    const allQueries = view.queries || [];
    const withCounts = hasCountsFor(allQueries);
    const queries = withCounts
      ? allQueries.filter(qy => Number(countByValue[qy.value]) > 0 || (state.facetQueries || []).includes(qy.value))
      : allQueries;
    // ul.list-group.mb-2 > li.list-group-item.text-uppercase(title) + entries.
    // A group with no matching results still renders its title li (JSP parity:
    // the sidebar keeps the group header even when empty).
    const ul = el("ul", { className: "list-group mb-2" });
    ul.appendChild(el("li", { className: "list-group-item text-uppercase", text: title }));
    queries.forEach(qy => {
      const active = (state.facetQueries || []).includes(qy.value);
      const li = el("li", { className: "list-group-item" + (active ? " active" : "") });
      const a = el("a", { attrs: { href: "#" } });
      const label = qy.label_key && qy.label_key.startsWith("labels.") ? t(qy.label_key) : (qy.label_key || qy.value);
      a.appendChild(document.createTextNode(label + " "));
      if (withCounts) {
        a.appendChild(el("span", { className: "badge rounded-pill text-bg-secondary float-end", text: String(Number(countByValue[qy.value]) || 0) }));
      }
      a.addEventListener("click", ev => {
        ev.preventDefault();
        const arr = state.facetQueries ? [...state.facetQueries] : [];
        const i = arr.indexOf(qy.value);
        if (i >= 0) arr.splice(i, 1); else arr.push(qy.value);
        state.facetQueries = arr;
        state.start = 0;
        state.offset = 0;
        runSearch();
      });
      li.appendChild(a);
      ul.appendChild(li);
    });
    body.appendChild(ul);
  });
}

function renderFacets(env, labels) {
  const body = document.getElementById("facet-body");
  if (!body) return;
  // Clear existing children without innerHTML = ""
  while (body.firstChild) body.removeChild(body.firstChild);

  // ZERO-RESULT: hide the whole facet sidebar (desktop aside + mobile filter button)
  // only when the search returned no documents AND no filter is applied — there is
  // nothing to refine, so an empty sidebar would be just noise. With a filter applied
  // the zero may well have been CAUSED by it, and the sidebar carries the only controls
  // that undo it (the active option itself, plus the reset link at its foot), so it
  // stays mounted. #facet-body keeps its base "d-none" (mobile-hidden) class; toggling
  // "d-md-block" controls its desktop visibility. The mobile filter toggle
  // (#facet-toggle-wrap) is hidden outright with "d-none".
  const mobileBody = document.getElementById("facet-body-mobile");
  const toggleWrap = document.getElementById("facet-toggle-wrap");
  const hasResults = (env.data || []).length > 0;
  const anyActive =
    Object.values(state.facets).some(arr => Array.isArray(arr) && arr.length > 0) ||
    Object.values(state.fields).some(arr => Array.isArray(arr) && arr.length > 0) ||
    (Array.isArray(state.facetQueries) && state.facetQueries.length > 0);
  const showFacets = hasResults || anyActive;
  body.classList.toggle("d-md-block", showFacets);
  if (toggleWrap) toggleWrap.classList.toggle("d-none", !showFacets);
  if (!showFacets) {
    if (mobileBody) while (mobileBody.firstChild) mobileBody.removeChild(mobileBody.firstChild);
    return;
  }

  // 1. Label facet — built from env.facet_field where name === "label" with per-label counts,
  //    zero-count suppressed, de-duplicated against the /labels list (SRCH-3).
  const facetField = env.facet_field || [];
  const labelValueSet = new Set((labels || []).map(l => l.value));
  const labelTitleByValue = new Map((labels || []).map(l => [l.value, l.label]));
  const labelField = facetField.find(f => f.name === "label");
  if (labelField) {
    const entries = (labelField.result || [])
      .filter(r => Number(r.count) > 0 && labelValueSet.has(r.value))
      .map(r => ({ labelText: labelTitleByValue.get(r.value) || r.value, value: r.value, count: r.count }));
    if (entries.length > 0) {
      body.appendChild(buildFacetGroup(t("labels.facet_label_title"), entries, "label"));
    }
  }

  // 2. User tags (features.user_tag) — the server returns only the tags the user may see, each
  //    with its name as label; other users' tags read with the shared prefix. Unlike the label
  //    facet, a click filters through fields.tag (the API's tag filter, ORing the selected
  //    tags); a selected tag stays listed so it can be cleared.
  const tagField = userTagEnabled() ? facetField.find(f => f.name === "tag") : null;
  if (tagField) {
    const selectedTags = state.fields.tag || [];
    const entries = (tagField.result || [])
      .filter(r => r && r.value && (Number(r.count) > 0 || selectedTags.includes(r.value)))
      .map(r => ({ labelText: tagLabel({ value: r.value, name: r.label, mine: r.mine }), value: r.value, count: r.count }));
    if (entries.length > 0) {
      body.appendChild(buildFacetGroup(t("tag.title"), entries, "tag", "fields"));
    }
  }

  // 3. Dynamic facet fields from API (excluding filetype, label and tag — rendered separately)
  for (const field of facetField) {
    if (field.name === "filetype" || field.name === "label" || field.name === "tag") continue;
    const entries = (field.result || []).map(r => ({ labelText: r.value, value: r.value, count: r.count }));
    if (entries.length > 0) {
      body.appendChild(buildFacetGroup(field.name, entries, field.name));
    }
  }

  // 4. Server-driven facet query views (timestamp ranges, size ranges, filetype
  //    ranges, etc.) (SRCH-4). The filetype group is one of these query views
  //    (filetype:html, filetype:word, …), matching the JSP sidebar — so there is
  //    no separate field-based filetype group (that produced a duplicate
  //    "ファイル種別" with no counts).
  renderFacetQueryViews(body, env);

  // Mirror the rendered facet groups into the mobile offcanvas (#facet-body-mobile).
  // The desktop aside (#facet-body) is the source of truth; clone its <ul> groups and
  // forward clone-anchor clicks to the originals so the offcanvas drives the same
  // searches. Re-rendered after each search (idempotent).
  const mobile = document.getElementById("facet-body-mobile");
  if (mobile) {
    while (mobile.firstChild) mobile.removeChild(mobile.firstChild);
    body.querySelectorAll("ul.list-group").forEach(ul => {
      const clone = ul.cloneNode(true);
      const srcAnchors = ul.querySelectorAll("li.list-group-item a");
      clone.querySelectorAll("li.list-group-item a").forEach((ca, i) => {
        const src = srcAnchors[i];
        if (src) ca.addEventListener("click", ev => { ev.preventDefault(); src.click(); });
      });
      mobile.appendChild(clone);
    });
  }

  // JSP parity (searchResults.jsp): when any facet filter is applied, show a
  // "reset" link at the foot of the facet sidebar that clears all facet selections.
  if (anyActive) {
    const buildReset = () => {
      const wrap = el("div", { className: "d-flex justify-content-end" });
      const link = el("a", {
        className: "btn btn-link btn-sm facet-reset",
        text: t("labels.facet_label_reset"),
        attrs: { href: "#", role: "button" }
      });
      link.addEventListener("click", ev => {
        ev.preventDefault();
        state.facets = {};
        state.fields = {};
        state.facetQueries = [];
        state.start = 0;
        state.offset = 0;
        runSearch();
      });
      wrap.appendChild(link);
      return wrap;
    };
    body.appendChild(buildReset());
    if (mobile) mobile.appendChild(buildReset());
  }
}

/**
 * Render the "Active filters" chip row above the results list.
 * Chips for: label facets, dynamic facets, filetype, facetQueries.
 * Each chip has a remove button that clears that specific filter.
 */
function renderActiveChips() {
  const container = document.getElementById("active-chips");
  if (!container) return;

  // Clear previous chips
  while (container.firstChild) container.removeChild(container.firstChild);

  const chips = [];

  // Build a deduplicated chip list for field-value filters.
  // state.facets and state.fields can both carry the same field (e.g. "label");
  // merging into a Set per field before building chips prevents duplicate entries.
  const chipFieldSets = {};
  for (const [field, values] of Object.entries(state.facets)) {
    (values || []).forEach(v => { (chipFieldSets[field] = chipFieldSets[field] || new Set()).add(v); });
  }
  for (const [field, values] of Object.entries(state.fields)) {
    if (field === "filetype") continue; // filetype handled separately below
    (Array.isArray(values) ? values : []).forEach(v => { (chipFieldSets[field] = chipFieldSets[field] || new Set()).add(v); });
  }

  for (const [field, valueSet] of Object.entries(chipFieldSets)) {
    valueSet.forEach(v => chips.push({
      // A tag reads as its name rather than "tag: <opaque value>".
      label: field === "tag" ? tagLabelOf(v) : field + ": " + v,
      remove: () => {
        // Remove from whichever store(s) hold this value.
        if (state.facets[field]) {
          const arr = state.facets[field];
          const idx = arr.indexOf(v);
          if (idx >= 0) arr.splice(idx, 1);
        }
        if (Array.isArray(state.fields[field])) {
          const arr = state.fields[field];
          const idx = arr.indexOf(v);
          if (idx >= 0) arr.splice(idx, 1);
        }
        state.start = 0;
        state.offset = 0;
        runSearch();
      }
    }));
  }

  // Filetype chips from state.fields.filetype
  (state.fields.filetype || []).forEach(v => chips.push({
    label: t("labels.facet_filetype_title") + ": " + t("labels.facet_filetype_" + v),
    remove: () => {
      const arr = state.fields.filetype ? [...state.fields.filetype] : [];
      const idx = arr.indexOf(v);
      if (idx >= 0) arr.splice(idx, 1);
      state.fields.filetype = arr;
      state.start = 0;
      state.offset = 0;
      runSearch();
    }
  }));

  // Facet query view chips (SRCH-4) — derive chip labels from cfg.facet_views value→label
  if (Array.isArray(state.facetQueries) && state.facetQueries.length > 0) {
    const cfg = api.getConfig() || {};
    const views = cfg.facet_views || [];
    // Build a flat value→label map from all facet_views queries
    const facetQueryLabelByValue = new Map();
    views.forEach(view => {
      const groupTitleKey = view.group_name || "";
      const groupTitle = groupTitleKey.startsWith("labels.") ? t(groupTitleKey) : groupTitleKey;
      (view.queries || []).forEach(qy => {
        const qLabel = qy.label_key && qy.label_key.startsWith("labels.") ? t(qy.label_key) : (qy.label_key || qy.value);
        facetQueryLabelByValue.set(qy.value, groupTitle ? groupTitle + ": " + qLabel : qLabel);
      });
    });
    state.facetQueries.forEach(v => chips.push({
      label: facetQueryLabelByValue.get(v) || v,
      remove: () => {
        const arr = state.facetQueries ? [...state.facetQueries] : [];
        const idx = arr.indexOf(v);
        if (idx >= 0) arr.splice(idx, 1);
        state.facetQueries = arr;
        state.start = 0;
        state.offset = 0;
        runSearch();
      }
    }));
  }

  if (chips.length === 0) {
    container.classList.add("d-none");
    return;
  }

  container.classList.remove("d-none");

  const label = el("span", { className: "active-chips-label text-muted small me-2", text: t("facet.active_filters") + ":" });
  container.appendChild(label);

  chips.forEach(chip => {
    const badge = el("span", { className: "badge rounded-pill active-chip me-1" });
    badge.appendChild(el("span", { text: chip.label }));

    const btn = el("button", {
      className: "btn-close btn-close-sm active-chip-remove",
      attrs: {
        type: "button",
        "aria-label": t("facet.remove") + " " + chip.label
      }
    });
    btn.addEventListener("click", chip.remove);
    badge.appendChild(btn);
    container.appendChild(badge);
  });
}

/**
 * Unified popular-words renderer — shared by home, empty-state, and results header slots.
 * JSP parity: first 3 words are always visible; index ≥ 3 carry class d-sm-inline-block
 * (hidden on xs, visible on sm+). No fixed upper-limit slice (was slice(0,5)).
 *
 * @param {string[]} words    - array of popular word strings
 * @param {Element}  targetEl - the container element to render into
 */
export function renderPopularWords(words, targetEl) {
  if (!targetEl) return;
  while (targetEl.firstChild) targetEl.removeChild(targetEl.firstChild);
  if (!words || words.length === 0) {
    targetEl.classList.add("d-none");
    return;
  }
  targetEl.classList.remove("d-none");
  const label = el("span", { className: "me-2", text: t("labels.search_popular_word_word") });
  targetEl.appendChild(label);
  words.forEach((w, i) => {
    // data-spa anchor: the router intercepts the click and navigates to
    // /search?q=w, which runFromUrl() turns into a full search (syncs inputs,
    // resets start, pushes history). No inline click handler — parity-r3 review:
    // an inline runSearch() here double-fired the search alongside the router.
    const a = el("a", {
      className: "me-1" + (i >= 3 ? " d-sm-inline-block d-none" : ""),
      text: w,
      attrs: {
        href: "search?q=" + encodeURIComponent(w),
        "data-spa": ""
      }
    });
    targetEl.appendChild(a);
  });
}

async function loadPopularWords() {
  const target = document.getElementById("popular-words");
  if (!target) return;
  const cfg = api.getConfig() || {};
  if (!cfg.features || !cfg.features.popular_word) return;
  try {
    const env = await api.get("/popular-words");
    const words = env.popular_words || [];
    if (words.length === 0) return;
    target.classList.remove("d-none");
    renderPopularWords(words, target);
  } catch { /* best-effort */ }
}

/**
 * Load popular words and render them into #results-popular-words when
 * features.popular_word is enabled (JSP parity for non-empty results page).
 */
async function loadResultsPopularWords() {
  const target = document.getElementById("results-popular-words");
  if (!target) return;
  const cfg = api.getConfig() || {};
  if (!cfg.features || !cfg.features.popular_word) {
    target.classList.add("d-none");
    return;
  }
  try {
    const env = await api.get("/popular-words");
    const words = env.popular_words || [];
    renderPopularWords(words, target);
  } catch { /* best-effort */ }
}

/**
 * Render related query buttons above the results list (Feature 1).
 * Queries come from /api/v2/related-query (key: `queries`).
 *
 * @param {string[]} queries
 */
function renderRelatedQueries(queries) {
  const container = document.getElementById("related-queries");
  if (!container) return;
  while (container.firstChild) container.removeChild(container.firstChild);
  if (!queries || queries.length === 0) {
    container.classList.add("d-none");
    return;
  }
  container.classList.remove("d-none");
  const label = el("span", { className: "related-queries-label text-muted small me-2", text: t("search.related_queries") + ":" });
  container.appendChild(label);
  queries.forEach(q => {
    const btn = el("a", {
      className: "btn btn-sm btn-outline-secondary me-1 mb-1",
      text: q,
      attrs: { href: "?q=" + encodeURIComponent(q) }
    });
    btn.addEventListener("click", ev => {
      ev.preventDefault();
      const input = document.getElementById("query");
      if (input) input.value = q;
      state.q = q;
      state.start = 0;
      state.offset = 0;
      runSearch();
    });
    container.appendChild(btn);
  });
}

/**
 * Render related content HTML above the active-chips row (Feature 2).
 * Content comes from /api/v2/related-content (key: `content`).
 * The HTML is written by an administrator, so it goes through sanitizeAdminHtml
 * from format.js: images, class and style survive as they did on the JSP page,
 * script does not.
 *
 * @param {string} html
 */
function renderRelatedContent(html) {
  const container = document.getElementById("related-content");
  if (!container) return;
  while (container.firstChild) container.removeChild(container.firstChild);
  if (!html || !html.trim()) {
    container.classList.add("d-none");
    return;
  }
  container.classList.remove("d-none");
  container.appendChild(sanitizeAdminHtml(html));
}

/**
 * Fetch related queries and content concurrently for the given query string.
 * Aborts on the provided signal so superseded requests are discarded cleanly.
 *
 * @param {string} q - current search query
 * @param {AbortSignal} signal
 */
async function loadRelated(q, signal) {
  if (!q) {
    renderRelatedQueries([]);
    renderRelatedContent("");
    return;
  }
  try {
    const [qEnv, cEnv] = await Promise.all([
      api.get("/related-queries", { q }, { signal }),
      api.get("/related-content", { q }, { signal })
    ]);
    renderRelatedQueries(qEnv.queries || []);
    renderRelatedContent(cEnv.content || "");
  } catch (e) {
    if (e && e.name === "AbortError") return; // superseded — ignore
    // best-effort: hide both sections on error
    renderRelatedQueries([]);
    renderRelatedContent("");
  }
}

/**
 * Bulk-sync favorite state for all result cards in a single request (Feature 5).
 * Calls GET /api/v2/favorites?query_id=<queryId> and updates each card's button.
 * On 401/AUTH_REQUIRED (unauthenticated) the function exits silently.
 *
 * @param {string} queryId
 */
async function syncFavorites(queryId) {
  if (!queryId) return;
  try {
    const env = await api.get("/favorites", { query_id: queryId });
    const favoriteSet = new Set((env.data || []).map(item => String(item.doc_id || item)));
    const list = document.getElementById("results");
    if (!list) return;
    list.querySelectorAll("li[data-doc-id]").forEach(li => {
      const btn = li.querySelector(".favorite-btn");
      if (!btn) return;
      const docId = li.dataset.docId;
      if (!docId) return;
      setFavoriteUi(btn, favoriteSet.has(docId), Number(btn.dataset.count) || 0);
    });
  } catch (e) {
    if (e && (e.code === "auth_required" || e.code === "AUTH_REQUIRED" || e.httpStatus === 401)) return; // unauthenticated — silent
    // other errors: ignore, favorites are best-effort
  }
}

function renderPagination(env) {
  // Tag-parity with searchResults.jsp pagination:
  //   nav#subfooter.mx-auto > ul.pagination.justify-content-center
  //     > li.page-item[.disabled] > a.page-link > span[aria-hidden] + span.visually-hidden (prev)
  //     > li.page-item[.active] > a.page-link (numbers; far pages get d-none d-sm-inline-block)
  //     > li.page-item > a.page-link > span.visually-hidden + span[aria-hidden] (next)
  const nav = document.getElementById("subfooter");
  const ul = document.getElementById("pagination");
  if (!nav || !ul) return;
  ul.innerHTML = "";
  // C.6: use prev_page / next_page flags — handles estimated counts correctly
  if (!env.prev_page && !env.next_page) { nav.classList.add("d-none"); return; }
  nav.classList.remove("d-none");

  const makeLi = (cls) => el("li", { className: cls });
  const makeLink = () => el("a", { className: "page-link", attrs: { href: "#" } });
  // A Previous or Next that leads nowhere (the first or the last page) has no href, so it is not a stop of the Tab
  // key. Without an href an <a> is no longer a link to assistive technology, so role="link" keeps it one and
  // aria-disabled says that it is there but cannot be used.
  const makeEdgeLink = (enabled) => (enabled ? makeLink() : el("a", { className: "page-link", attrs: { role: "link", "aria-disabled": "true" } }));

  // Navigate to a page and scroll back to the top so the new results start in view.
  const goToPage = (start) => {
    state.start = Math.max(0, start);
    if (state.start === 0) state.offset = 0;
    syncUrlParams(true);
    runSearch();
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  // Prev
  {
    const li = makeLi("page-item" + (env.prev_page ? "" : " disabled"));
    li.setAttribute("aria-label", t("pagination.prev"));
    const a = makeEdgeLink(env.prev_page);
    const s1 = el("span", { attrs: { "aria-hidden": "true" } });
    s1.appendChild(document.createTextNode("«"));
    a.appendChild(s1);
    a.appendChild(document.createTextNode(" "));
    a.appendChild(el("span", { className: "visually-hidden", text: t("pagination.prev") }));
    a.addEventListener("click", ev => {
      ev.preventDefault();
      if (env.prev_page) goToPage(state.start - state.num);
    });
    li.appendChild(a);
    ul.appendChild(li);
  }

  // Page numbers
  (env.page_numbers || []).forEach(n => {
    // page_numbers come back as strings ("1") while page_number is a number (1),
    // so coerce before comparing — otherwise the current page never gets .active.
    const pageNum = Number(n);
    const isFar = Math.abs(pageNum - env.page_number) > 2;
    const li = makeLi("page-item" + (pageNum === env.page_number ? " active" : "") + (isFar ? " d-none d-sm-inline-block" : ""));
    const a = makeLink();
    a.textContent = String(pageNum);
    if (pageNum === env.page_number) a.setAttribute("aria-current", "page");
    a.addEventListener("click", ev => { ev.preventDefault(); goToPage((pageNum - 1) * state.num); });
    li.appendChild(a);
    ul.appendChild(li);
  });

  // Next
  {
    const li = makeLi("page-item" + (env.next_page ? "" : " disabled"));
    li.setAttribute("aria-label", t("pagination.next"));
    const a = makeEdgeLink(env.next_page);
    a.appendChild(el("span", { className: "visually-hidden", text: t("pagination.next") }));
    a.appendChild(document.createTextNode(" "));
    const s2 = el("span", { attrs: { "aria-hidden": "true" } });
    s2.appendChild(document.createTextNode("»"));
    a.appendChild(s2);
    a.addEventListener("click", ev => {
      ev.preventDefault();
      if (env.next_page) goToPage(state.start + state.num);
    });
    li.appendChild(a);
    ul.appendChild(li);
  }
}

/**
 * The star's state. /api/v2 can only add a favorite (POST /documents/{id}/favorite answers a
 * repeat as an idempotent success, and there is no way to remove one), so a favorited star says
 * it is a favorite and offers nothing: it is not a toggle that a second click could undo. The
 * legacy search page (15.8) did the same, swapping the star link for a plain favorited star.
 */
function setFavoriteUi(btn, on, count) {
  btn.setAttribute("aria-pressed", on ? "true" : "false");
  btn.setAttribute("aria-label", on ? t("result.favorite_added") : t("result.favorite_add"));
  // aria-disabled, not disabled: a button that disables itself under the keyboard drops the focus.
  if (on) btn.setAttribute("aria-disabled", "true"); else btn.removeAttribute("aria-disabled");
  const icon = btn.querySelector("i");
  // Font Awesome 5+: solid star when favorited, regular (outline) when not.
  // (fa-star-o is FA4 syntax and renders nothing with this theme's FA build.)
  if (icon) icon.className = on ? "fas fa-star" : "far fa-star";
  btn.dataset.count = String(count);
  // Show or hide the count badge next to the star icon
  let countEl = btn.querySelector(".favorite-count");
  if (count > 0) {
    if (!countEl) {
      countEl = el("span", { className: "favorite-count" });
      btn.appendChild(countEl);
    }
    countEl.textContent = String(count);
  } else if (countEl) {
    btn.removeChild(countEl);
  }
}

async function addFavorite(docId, btn, queryId) {
  if (btn.getAttribute("aria-pressed") === "true") return;
  try {
    // #3 (parity js/search.js:137): include query_id so the click is attributed to its query.
    const env = await api.post("/documents/" + encodeURIComponent(docId) + "/favorite", { query_id: queryId || "" });
    setFavoriteUi(btn, !!env.favorite, env.count || 0);
  } catch (e) {
    // 401/AUTH_REQUIRED: adding a favorite requires login (FavoritePostHandler gate).
    // 403: the CSRF gate rejects a stale session-bound token (e.g. the guest session
    // expired between page load and the click) *before* the auth check runs, so a
    // guest click can surface as 403 instead of 401. Logging in through the modal
    // issues a fresh session + token, so treat both the same.
    if (isAuthError(e)) showLoginModal();
  }
}

/**
 * HOME-RESET: Silently reset drawer option controls (num/sort/lang/label + geo) to
 * their default DOM state without dispatching change events or triggering a re-search.
 * Shared by clearSearchState() and the #searchOptionsClearButton handler (SRCH-6681).
 */
function resetOptionsDOM() {
  // Geo inputs.
  ["geo-lat", "geo-lon", "geo-distance"].forEach(id => { const e = document.getElementById(id); if (e) e.value = ""; });
  // Drawer selects: single → selectedIndex 0; multiple → deselect all.
  ["numSearchOption", "sortSearchOption", "langSearchOption", "labelSearchOption"].forEach(id => {
    const sel = document.getElementById(id);
    if (!sel) return;
    if (sel.multiple) { Array.from(sel.options).forEach(o => { o.selected = false; }); }
    else { sel.selectedIndex = 0; }
  });
}

/**
 * HOME-RESET (SRCH-6681): Authoritatively reset all search state and option controls
 * when navigating back to the home view.  This is a *silent* reset — no change events
 * are dispatched and no re-search is triggered.  app.js calls this from the home route
 * handler so the SPA matches JSP parity (index.jsp is re-rendered on every request).
 *
 * Resets:
 *  - module-level `state` to initial values
 *  - geo inputs (#geo-lat, #geo-lon, #geo-distance)
 *  - drawer selects (#numSearchOption, #sortSearchOption, #langSearchOption, #labelSearchOption)
 *  - both query inputs via syncSearchInputs("") (#query + #contentQuery)
 */
export function clearSearchState() {
  // Reset module-level state to initial values. JSP parity (RootAction → buildFormParams):
  // the home page starts from the remembered or default page size and pre-selects the
  // user's default labels and sort.
  const cfg = api.getConfig();
  const defaultLabels = cfg && Array.isArray(cfg.default_label_values) ? cfg.default_label_values : [];
  state.q             = "";
  state.start         = 0;
  state.offset        = 0;
  state.num           = initialNum();
  state.sort          = (cfg && cfg.default_sort) || "";
  state.lang          = [];
  state.sdh           = "";
  state.groupBy       = "";
  state.as            = {};
  state.facets        = {};
  state.fields        = defaultLabels.length > 0 ? { label: [...defaultLabels] } : {};
  state.facetQueries  = [];
  state.exQ           = [];
  state.geo           = { lat: "", lon: "", distance: "" };
  state.requestedTime = 0;
  state.highlightParams = "";

  // Reset DOM controls silently (no change dispatch), then show the defaults in the
  // drawer selects once the option lists can be built.
  resetOptionsDOM();
  if (cfg) renderSearchOptions();

  // Clear both query inputs (header #query + home #contentQuery).
  syncSearchInputs("");
}

/** sessionStorage key of the page size last searched with (JSP: session attribute resultsPerPage). */
const NUM_STORAGE_KEY = "fess.search.num";

/**
 * Page size for a search whose URL has no num: the size remembered for this tab, capped at
 * page_size_max and rounded down to an offered num option (the smallest option when it is
 * below all of them); otherwise page_size_default; otherwise 10.
 */
export function initialNum() {
  const cfg = api.getConfig() || {};
  const pageSizeDefault = Number(cfg.page_size_default);
  const fallback = pageSizeDefault > 0 ? pageSizeDefault : 10;
  let stored = 0;
  try {
    stored = Math.trunc(Number(sessionStorage.getItem(NUM_STORAGE_KEY)));
  } catch { /* storage unavailable (e.g. blocked site data) */ }
  if (!(stored > 0)) return fallback;
  const max = Number(cfg.page_size_max);
  const capped = max > 0 ? Math.min(stored, max) : stored;
  const options = (cfg.num_options || []).map(Number).filter(n => n > 0).sort((a, b) => a - b);
  if (options.length === 0) return capped;
  const lower = options.filter(n => n <= capped);
  return lower.length > 0 ? lower[lower.length - 1] : options[0];
}

/** Remember the page size of an explicit search for this tab. */
function rememberNum(num) {
  try {
    sessionStorage.setItem(NUM_STORAGE_KEY, String(num));
  } catch { /* storage unavailable */ }
}

/** Forget the remembered page size (on logout, as the JSP session attribute ended with the session). */
export function forgetNum() {
  try {
    sessionStorage.removeItem(NUM_STORAGE_KEY);
  } catch { /* storage unavailable */ }
}

// Exported for later tasks (facets, pagination, etc.) to mutate state and re-run.
export const _state = state;
// renderPopularWords is exported inline at its declaration (line ~1515); do NOT
// re-export it here — a duplicate export is a module-level SyntaxError that aborts
// the entire SPA bootstrap (app.js never runs, so the home view never renders).
export { safeHref, runSearch, el, buildResultCard, buildGoUrl, renderSearchOptions, syncSearchInputs, ensureOsddLink };
