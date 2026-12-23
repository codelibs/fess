// SPDX-License-Identifier: Apache-2.0
// The candidate dropdown of a search box: one controller per input, fed by providers that fetch the
// candidates. The controller owns the list, the selection, the keys, the mouse, the focus handling and
// the life cycle of the requests; it knows nothing about where a candidate comes from.

import { t } from "./i18n.js";

// Delay of the close after blur: a click on a candidate has to get in first.
const BLUR_CLOSE_DELAY_MS = 150;

/**
 * @typedef {Object} Candidate
 * @property {string} type - kind of the candidate, used in its element id and data-candidate-type
 * @property {string} text - the query: written into the box by the keys and when the candidate is chosen
 * @property {string} summary - the conditions that go with the query; "" when there is none
 * @property {Object} [conditions] - conditions for the provider's choose() to restore
 */

/**
 * @typedef {"input" | "click" | "ArrowDown" | "ArrowUp"} Trigger
 */

/**
 * @typedef {Object} CandidateProvider
 * @property {string} icon - Font Awesome classes of the icon shown before each of its candidates
 * @property {string} labelKey - message key that names the kind of its candidates to a screen reader
 * @property {number} debounceMs - quiet time after typing before fetch() is called
 * @property {(request: { trigger: Trigger, query: string }) => boolean} accepts - true when the provider
 *   has candidates to offer for `query` (the trimmed text of the box) on this trigger
 * @property {(query: string, options: { signal: AbortSignal }) => Promise<Candidate[]>} fetch - signal is
 *   aborted when the candidates are no longer wanted or took too long
 * @property {(candidate: Candidate, context: { input: HTMLInputElement }) => void} choose - acts on a
 *   chosen candidate; its text is already in the box and the list is closed
 */

/**
 * @typedef {Object} CandidateEntry
 * @property {CandidateProvider} provider - the provider the candidate came from
 * @property {Candidate} candidate
 */

/**
 * Attach the candidate list to a text input. The candidates of every provider that accepts a trigger are
 * shown as one list, in the order of `providers` unless `options.arrange` says otherwise; candidates are
 * built with createElement/textContent only. The list appears when every provider has answered, failed or
 * run out of time. When all of them failed, a shown list stays only if it belongs to the text in the box.
 *
 * Keys: ArrowDown/ArrowUp on a shown list move the selection and write the selected candidate into the
 * box, with a "none" step holding the typed text between the last and the first candidate; on a closed
 * list they open it. Enter/Tab choose the selected candidate, Escape closes the list and restores the
 * typed text. Keys of an input method composition, with Ctrl/Meta/Shift, or already handled by someone
 * else are ignored. The mouse selects only while it moves over the list and never writes into the box.
 *
 * Call it once per input: attaching the same input again without destroy() would double every
 * listener. A screen that rebuilds its DOM calls destroy() on the previous controller first.
 *
 * @param {HTMLInputElement} input    - the text field to attach to
 * @param {HTMLElement}      dropdown - a <ul role="listbox"> that will be populated with <li> candidates
 * @param {CandidateProvider[]} providers
 * @param {{
 *   arrange?: (entries: CandidateEntry[], query: string) => CandidateEntry[],
 *   timeoutMs?: number
 * }} [options] - arrange: the entries to show, made from those of the providers that succeeded for
 *   `query`; timeoutMs: how long each provider may take when several are asked at once, so that a slow
 *   one does not hold back the others. A single provider is waited for.
 * @returns {{ close: () => void, revert: () => void, destroy: () => void } | undefined}
 *   close: drop the list and every pending or in-flight request (call it when the form is submitted or the
 *   route changes); revert: close, and first put the typed text back over a candidate the keys wrote into
 *   the box (call it when the candidates may no longer be shown to whoever is at the page); destroy: close
 *   and remove all listeners, for an input that is thrown away
 */
export function attachCandidates(input, dropdown, providers, { arrange = (entries) => entries, timeoutMs } = {}) {
  if (!input || !dropdown) return;
  const listeners = new AbortController();
  const { signal } = listeners;

  // The shown list as CandidateEntry objects, in the order of its <li> elements.
  let entries = [];
  // The query the shown list answers; null while there is no list.
  let shownQuery = null;
  // The box's value from before the keys first wrote a candidate into it; null while they have not.
  let originalInput = null;
  // Only a selection made by the mouse is dropped when the mouse leaves the list.
  let selectedByMouse = false;
  let debounceTimer = null;
  let blurTimer = null;
  // Number of the request whose response may still be shown. A transport may ignore an abort, so the
  // number is checked after the await.
  let seq = 0;
  // Aborts the latest request.
  let requestAbort = null;
  // { query, providers } of a request started by a click or an arrow key that is still wanted, so that
  // held or repeated keys do not pile up requests.
  let openingRequest = null;

  const items = () => Array.from(dropdown.querySelectorAll(".list-group-item"));
  const selectedIndex = () => items().findIndex((li) => li.classList.contains("active"));
  const isListShown = () => !dropdown.classList.contains("d-none") && entries.length > 0;
  // Something else has the focus, or the tab or window was switched: then the input stays the
  // activeElement and only document.hasFocus() tells.
  const isLeft = () => !document.hasFocus() || document.activeElement !== input;
  const acceptingProviders = (trigger, query) => providers.filter((p) => p.accepts({ trigger, query }));

  // Moving the number on is not enough: a scheduled request would take a new number when it runs and
  // open the list again, so the timer is cleared too.
  const cancelPending = () => {
    clearTimeout(debounceTimer);
    seq++;
    requestAbort?.abort();
    openingRequest = null;
  };

  const writeInput = (value) => {
    input.value = value;
    input.setSelectionRange(value.length, value.length);
  };
  const highlight = (activeIndex) => {
    const list = items();
    list.forEach((li, i) => {
      li.classList.toggle("active", i === activeIndex);
      li.setAttribute("aria-selected", i === activeIndex ? "true" : "false");
    });
    if (activeIndex >= 0) input.setAttribute("aria-activedescendant", list[activeIndex].id);
    else input.removeAttribute("aria-activedescendant");
  };
  const discardSelection = () => {
    originalInput = null;
    selectedByMouse = false;
    highlight(-1);
  };
  const restoreSelection = () => {
    if (originalInput !== null) writeInput(originalInput);
    discardSelection();
  };
  const moveSelection = (step) => {
    const current = selectedIndex();
    const lastIndex = entries.length - 1;
    const next = step > 0
      ? (current >= lastIndex ? -1 : current + 1)
      : (current === -1 ? lastIndex : current - 1);
    if (next === -1) {
      restoreSelection();
      return;
    }
    if (originalInput === null) originalInput = input.value;
    selectedByMouse = false;
    highlight(next);
    writeInput(entries[next].candidate.text);
  };

  const clearList = () => {
    while (dropdown.firstChild) dropdown.removeChild(dropdown.firstChild);
    entries = [];
    shownQuery = null;
  };
  const close = () => {
    // After destroy() the box may belong to a newer attach: this controller must not touch it.
    if (signal.aborted) return;
    cancelPending();
    clearList();
    discardSelection();
    dropdown.classList.add("d-none");
    input.setAttribute("aria-expanded", "false");
  };
  const revert = () => {
    if (signal.aborted) return;
    restoreSelection();
    close();
  };
  const destroy = () => {
    clearTimeout(blurTimer);
    close();
    listeners.abort();
  };

  const chooseEntry = ({ provider, candidate }) => {
    input.value = candidate.text;
    close();
    provider.choose(candidate, { input });
  };

  const createItem = (entry, index) => {
    const { icon, labelKey } = entry.provider;
    const { type, text, summary } = entry.candidate;
    const li = document.createElement("li");
    li.className = "list-group-item";
    li.id = input.id + "-" + type + "-" + index;
    li.dataset.candidateType = type;
    li.setAttribute("role", "option");
    li.setAttribute("aria-selected", "false");

    const iconElement = document.createElement("i");
    iconElement.className = "candidate-icon text-body-secondary " + icon;
    iconElement.setAttribute("aria-hidden", "true");
    li.appendChild(iconElement);
    const labelElement = document.createElement("span");
    labelElement.className = "visually-hidden";
    labelElement.textContent = t(labelKey);
    li.appendChild(labelElement);
    // Keeps the two words apart for a screen reader; the space collapses on screen, where the hidden
    // name is out of the flow and nothing else precedes it.
    li.appendChild(document.createTextNode(" "));
    const textElement = document.createElement("span");
    textElement.className = "candidate-text";
    textElement.textContent = text;
    li.appendChild(textElement);
    if (summary) {
      const summaryElement = document.createElement("small");
      summaryElement.className = "candidate-summary text-body-secondary ms-2";
      summaryElement.textContent = summary;
      li.appendChild(summaryElement);
    }
    li.addEventListener("mousedown", (ev) => {
      ev.preventDefault();
      chooseEntry(entry);
    });
    return li;
  };
  const show = (nextEntries, query) => {
    clearList();
    entries = nextEntries;
    shownQuery = query;
    entries.forEach((entry, i) => dropdown.appendChild(createItem(entry, i)));
    dropdown.classList.remove("d-none");
    input.setAttribute("aria-expanded", "true");
  };

  // `byClick`: unlike typing or a key, a click event does not show that the box has the focus.
  const request = async (requestProviders, query, { byClick = false } = {}) => {
    const requestSeq = ++seq;
    const abort = new AbortController();
    requestAbort = abort;
    const timeoutTimer = timeoutMs !== undefined && requestProviders.length > 1
      ? setTimeout(() => abort.abort(), timeoutMs)
      : undefined;
    const results = await Promise.allSettled(requestProviders.map((p) => fetchUntilAbort(p, query, abort.signal)));
    clearTimeout(timeoutTimer);
    if (requestSeq !== seq) return;
    openingRequest = null;
    // Compare with what the user typed, not with a candidate the arrow keys wrote over it while this
    // request was on the way. A detached input belongs to a screen that has been rebuilt.
    const typedText = originalInput ?? input.value;
    if (typedText.trim() !== query || !input.isConnected) return;
    // No list for a click on a box that is left: no blur would come to close it.
    if (byClick && isLeft()) return;
    if (results.every((result) => result.status === "rejected")) {
      // A list for another query would pass for the candidates of this one.
      if (shownQuery !== query) revert();
      return;
    }
    const fetchedEntries = results.flatMap((result, i) => result.status === "fulfilled"
      ? result.value.map((candidate) => ({ provider: requestProviders[i], candidate }))
      : []);
    const nextEntries = arrange(fetchedEntries, query);
    // The list the arrow keys were walking goes away: put the typed text back first.
    restoreSelection();
    if (nextEntries.length === 0) {
      close();
      return;
    }
    show(nextEntries, query);
  };

  /** Fetch without waiting, for a click or an arrow key. False when no provider has anything to offer. */
  const open = (trigger) => {
    const query = input.value.trim();
    const accepting = acceptingProviders(trigger, query);
    if (accepting.length === 0) return false;
    const isAlreadyRequested = openingRequest !== null
      && openingRequest.query === query
      && openingRequest.providers.length === accepting.length
      && accepting.every((p, i) => p === openingRequest.providers[i]);
    if (isAlreadyRequested) return true;
    cancelPending();
    // A list that something else hid may have left a selection behind.
    discardSelection();
    openingRequest = { query, providers: accepting };
    request(accepting, query, { byClick: trigger === "click" });
    return true;
  };

  input.addEventListener("input", () => {
    cancelPending();
    // The text in the box is the user's now, also when it started as a candidate.
    discardSelection();
    const query = input.value.trim();
    const accepting = acceptingProviders("input", query);
    // Candidates of a provider that has nothing for the new text, or of an empty box once there is text
    // (and the other way round), must not wait for the next response: the arrow keys would walk them.
    const isEmptinessChanged = shownQuery !== null && (shownQuery === "") !== (query === "");
    if (isEmptinessChanged || entries.some((entry) => !accepting.includes(entry.provider))) close();
    if (accepting.length === 0) return;
    const debounceMs = Math.max(...accepting.map((p) => p.debounceMs));
    debounceTimer = setTimeout(() => request(accepting, query), debounceMs);
  }, { signal });

  input.addEventListener("click", () => {
    if (!isListShown()) open("click");
  }, { signal });

  input.addEventListener("keydown", (ev) => {
    if (ev.defaultPrevented || isImeKey(ev) || ev.ctrlKey || ev.metaKey || ev.shiftKey) return;
    switch (ev.key) {
      case "ArrowDown":
      case "ArrowUp": {
        if (isListShown()) {
          ev.preventDefault();
          moveSelection(ev.key === "ArrowDown" ? 1 : -1);
          return;
        }
        if (open(ev.key)) ev.preventDefault();
        return;
      }
      case "Enter": {
        if (!isListShown()) return;
        const selected = entries[selectedIndex()];
        if (!selected) {
          close(); // the form's own submit goes on
          return;
        }
        ev.preventDefault();
        chooseEntry(selected);
        return;
      }
      case "Tab": {
        const selected = isListShown() ? entries[selectedIndex()] : undefined;
        if (!selected) return;
        ev.preventDefault();
        chooseEntry(selected);
        return;
      }
      case "Escape": {
        // A scheduled request, or one on the wire, would open the list after the Escape.
        cancelPending();
        // Without a list there is nothing to close: the key is left to the browser.
        if (!isListShown()) return;
        // type=search clears the box on Escape unless the key is prevented.
        ev.preventDefault();
        restoreSelection();
        close();
        return;
      }
    }
  }, { signal });

  // mousemove, not mouseover/mouseenter: a list that is redrawn under a resting pointer must not
  // select what happens to be below it.
  dropdown.addEventListener("mousemove", (ev) => {
    if (!(ev.target instanceof Element)) return;
    const index = items().indexOf(ev.target.closest(".list-group-item"));
    if (index === -1 || index === selectedIndex()) return;
    selectedByMouse = true;
    highlight(index);
  }, { signal });
  dropdown.addEventListener("mouseleave", () => {
    if (!selectedByMouse) return;
    selectedByMouse = false;
    highlight(-1);
  }, { signal });

  // The box keeps its text, the user's or a candidate left in place. The list closes after a delay, and
  // only if the box is still left then (see isLeft()).
  input.addEventListener("blur", () => {
    discardSelection();
    cancelPending();
    clearTimeout(blurTimer);
    blurTimer = setTimeout(() => {
      if (isLeft()) close();
    }, BLUR_CLOSE_DELAY_MS);
  }, { signal });
  input.addEventListener("focus", () => clearTimeout(blurTimer), { signal });

  return { close, revert, destroy };
}

/**
 * provider.fetch(), rejected as soon as `signal` is aborted: a provider may ignore its signal, and the
 * list must not wait for it.
 */
function fetchUntilAbort(provider, query, signal) {
  return new Promise((resolve, reject) => {
    signal.addEventListener("abort", () => reject(signal.reason), { once: true });
    // The async wrapper turns a synchronous throw of fetch() into a rejection.
    (async () => provider.fetch(query, { signal }))().then(resolve, reject);
  });
}

/**
 * True for a key event that belongs to an input method editor: while a composition is
 * open the arrow keys pick a conversion and Enter commits the text, so the candidate list
 * must not act on them. Safari reports isComposing=false on the Enter that ends a
 * composition but still sets keyCode 229.
 *
 * @param {KeyboardEvent} ev
 * @returns {boolean}
 */
export function isImeKey(ev) {
  return ev.isComposing || ev.keyCode === 229;
}
