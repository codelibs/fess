// SPDX-License-Identifier: Apache-2.0
// Suggest (autocomplete) wiring shared by the search screens: key handling, the /suggest-words
// request and the candidate list. Imports only lower-level modules (never search.js) so that
// search.js, app.js and advance.js can all import it without a cycle.

import * as api from "./api.js";

// Quiet time after the last keystroke before /suggest-words is requested.
const DEBOUNCE_MS = 150;
// Delay of the close after blur: a click on a candidate has to get in first. The recent-searches list
// (attachSearchHistory in search.js) closes after the same delay.
const BLUR_CLOSE_DELAY_MS = 150;

/**
 * Google-style arrow-key handling of attachSuggest():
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
 * @param {AbortSignal} signal - aborting it removes the listeners added to `input` and `dropdown`
 * @returns {{ restoreSelection: () => void, discardSelection: () => void }}
 */
function bindSuggestKeys(input, dropdown, { open, hide, choose, cancelPending }, signal) {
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
  }, { signal });
  // The mouse selects only while it moves: a list that is redrawn under a resting pointer
  // (mouseover/mouseenter would fire then) does not select what happens to be below it.
  dropdown.addEventListener("mousemove", (ev) => {
    if (isShowingHistory() || !(ev.target instanceof Element)) return;
    const candidate = ev.target.closest(CANDIDATE);
    if (!candidate || candidate === selectedItem()) return;
    selectedByMouse = true;
    highlight(items(), items().indexOf(candidate));
  }, { signal });
  // Leaving the list drops a selection the mouse made; one made with the keys stays.
  dropdown.addEventListener("mouseleave", () => {
    if (!selectedByMouse) return;
    selectedByMouse = false;
    highlight(items(), -1);
  }, { signal });
  // Typing and leaving the box keep what is in the box: the text is the user's, or the candidate
  // left in place like Google does. blur discards at once and cancels the pending suggest; the lists
  // close on their own delay.
  input.addEventListener("input", discardSelection, { signal });
  input.addEventListener("blur", () => {
    discardSelection();
    cancelPending();
  }, { signal });

  return { restoreSelection, discardSelection };
}

/**
 * Attach autocomplete to a text input and its dropdown list: the debounced /suggest-words request,
 * the candidate list, the keys (bindSuggestKeys) and the blur handling. Candidates are built with
 * createElement/textContent only.
 *
 * Call it once per input: attaching the same input again without destroy() would double every
 * listener. A screen that rebuilds its DOM calls destroy() on the previous controller first.
 *
 * @param {HTMLInputElement} input    - the text field to attach to
 * @param {HTMLElement}      dropdown - a <ul> that will be populated with <li> suggestions
 * @param {{
 *   submitOnSelect?: boolean,
 *   lang?: string[] | (() => string[]),
 *   label?: string[] | (() => string[])
 * }} [opts] - submitOnSelect (opt-in): a chosen candidate is put into the input and a submit event is
 *   dispatched on the input's form (home page and results header, like the JSP suggestor.js); without
 *   it the candidate is only put into the input (advanced search: its other fields are still empty).
 *   lang / label: the filters sent with the request, as an array or a function (a getter works too) that
 *   is read on every request, so they follow the screen's current conditions. Nothing is sent while empty.
 * @returns {{ close: () => void, destroy: () => void } | undefined}
 *   close: drop the list and every pending or in-flight request (call it when the form is submitted or the
 *   route changes); destroy: close and remove all listeners, for an input that is thrown away
 */
export function attachSuggest(input, dropdown, opts = {}) {
  if (!input || !dropdown) return;
  const listeners = new AbortController();
  const { signal } = listeners;
  let timer = null;
  let blurTimer = null;
  // Number of the request whose response may still be shown. Anything that makes a response in flight
  // unwanted (newer text, Escape, blur, the list closed) moves it on, and render() drops a response that
  // does not carry it: a transport may ignore an abort, so the number is checked after the await.
  let seq = 0;
  const cancelPending = () => {
    clearTimeout(timer);
    timer = null;
    seq++;
  };
  const close = () => {
    // After destroy() the box may belong to a newer attach: this controller must not touch it.
    if (signal.aborted) return;
    cancelPending();
    while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
    dropdown.classList.add("d-none");
    input.setAttribute("aria-expanded", "false");
    input.removeAttribute("aria-activedescendant");
    keys.discardSelection();
  };
  const destroy = () => {
    clearTimeout(blurTimer);
    close();
    listeners.abort();
  };
  const choose = (text) => {
    input.value = text;
    close();
    if (opts.submitOnSelect) {
      const form = input.form || input.closest("form");
      if (form) form.dispatchEvent(new Event("submit"));
      return;
    }
    input.focus();
  };
  // opts.lang / opts.label are read here, not once at attach time (a getter is read on every access).
  const readFilter = (value) => {
    const filter = typeof value === "function" ? value() : value;
    return Array.isArray(filter) ? filter : [];
  };
  const render = async (q, isCurrent = () => true) => {
    if (!q || q.length < 1) { close(); return; }
    const mySeq = ++seq;
    try {
      const params = { q, num: 10, fn: ["_default", "content", "title"] };
      const lang = readFilter(opts.lang);
      if (lang.length > 0) params.lang = lang;
      const label = readFilter(opts.label);
      if (label.length > 0) params.label = label;
      const env = await api.get("/suggest-words", params);
      // A response for an input that left the document (a screen rebuilt its DOM) must not touch it.
      if (mySeq !== seq || !isCurrent() || !input.isConnected) return;
      const items = env.suggest_words || [];
      // A new response replaces the list the arrow keys were walking: put the typed text back first.
      keys.restoreSelection();
      while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
      if (items.length === 0) { close(); return; }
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
    if (v === "") { close(); return; }
    timer = setTimeout(() => render(v), DEBOUNCE_MS);
  }, { signal });
  // The timer is the input's own, and it closes only a box that is still left: focusing the box again
  // before it fires keeps the list (the user clicked back in, or a newer suggest has been shown since).
  // Switching to another tab or window also fires blur, but activeElement stays on the input; the page
  // having lost the focus (document.hasFocus() false) counts as left too.
  input.addEventListener("blur", () => {
    clearTimeout(blurTimer);
    blurTimer = setTimeout(() => {
      if (!document.hasFocus() || document.activeElement !== input) close();
    }, BLUR_CLOSE_DELAY_MS);
  }, { signal });
  input.addEventListener("focus", () => clearTimeout(blurTimer), { signal });
  const keys = bindSuggestKeys(input, dropdown, {
    open: render,
    hide: close,
    choose,
    cancelPending,
  }, signal);
  return { close, destroy };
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
export function isImeKey(ev) {
  return ev.isComposing || ev.keyCode === 229;
}
