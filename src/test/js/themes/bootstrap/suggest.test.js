// SPDX-License-Identifier: Apache-2.0
// Unit tests for suggest.js, the suggest (autocomplete) wiring shared by the header, the home page
// and the advanced search. The real suggest.js runs; only api.js is mocked, so the /suggest-words
// transport is controllable: a request is answered at once (answer()) or held until the test
// resolves it (holdResponses()), which makes the order of the responses explicit.
//
// What is covered here is the shared behaviour (request timing, parameters, rendering, the
// races between a request and Escape/blur/close(), blur handling, independence of several boxes,
// destroy(), ARIA). The screens' own wiring (submit, route change, the filters each screen passes)
// is covered in search.test.js, app.test.js, advance.test.js and search-history.test.js.
//
// Timers are fake and every response is resolved by hand, so a test gives the same result on each run.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { resetDom } from "../../helpers/dom.js";

vi.mock("../../../../main/webapp/themes/bootstrap/assets/api.js", () => ({
  get: vi.fn(),
}));

import * as api from "../../../../main/webapp/themes/bootstrap/assets/api.js";
import { isImeKey } from "../../../../main/webapp/themes/bootstrap/assets/candidates.js";
import { attachSuggest, createSuggestProvider } from "../../../../main/webapp/themes/bootstrap/assets/suggest.js";

const DEBOUNCE_MS = 150;
const BLUR_CLOSE_MS = 150;

beforeEach(() => {
  vi.useFakeTimers();
  resetDom();
  api.get.mockReset();
});
afterEach(() => {
  vi.useRealTimers();
  resetDom();
});

// --- helpers -----------------------------------------------------------------------------------

/** A form with a search box and the (hidden) list of its candidates, attached to the document. */
function mountBox(id = "sg") {
  const form = document.createElement("form");
  const input = document.createElement("input");
  input.id = id;
  input.type = "search";
  input.setAttribute("aria-expanded", "false");
  const dd = document.createElement("ul");
  dd.id = id + "-list";
  dd.className = "d-none";
  dd.setAttribute("role", "listbox");
  form.append(input, dd);
  document.body.append(form);
  return { form, input, dd };
}

const wordsOf = (words) => ({ suggest_words: words.map((text) => ({ text })) });

/** Every /suggest-words request is answered at once with `words`. */
function answer(words) {
  api.get.mockImplementation(async () => wordsOf(words));
}

/**
 * Every request stays open until the test settles it: requests[n].resolve(words) / .reject(error).
 * `params` is what the request was sent with.
 */
function holdResponses() {
  const requests = [];
  api.get.mockImplementation((path, params) => new Promise((resolve, reject) => {
    requests.push({
      path,
      params,
      resolve: (words) => resolve(wordsOf(words)),
      reject,
    });
  }));
  return requests;
}

const suggestCalls = () => api.get.mock.calls.filter((c) => c[0] === "/suggest-words");
const lastParams = () => suggestCalls().at(-1)[1];

function typeText(input, text) {
  input.value = text;
  input.dispatchEvent(new Event("input"));
}

/** Let the pending microtasks (a settled request, its rendering) run, without moving the clock. */
const flush = () => vi.advanceTimersByTimeAsync(0);

/** Type `text`, wait out the debounce and let the answer render. */
async function typeAndShow(input, text = "he") {
  typeText(input, text);
  await vi.advanceTimersByTimeAsync(DEBOUNCE_MS);
}

function pressKey(input, key, init = {}) {
  const ev = new KeyboardEvent("keydown", { key, bubbles: true, cancelable: true, ...init });
  input.dispatchEvent(ev);
  return ev;
}

const items = (dd) => [...dd.querySelectorAll("li")];
const texts = (dd) => items(dd).map((li) => li.querySelector(".candidate-text").textContent);
const isShown = (dd) => !dd.classList.contains("d-none");

/** The list is closed the way close() leaves it: hidden, empty, collapsed, nothing referenced. */
function expectClosed(input, dd) {
  expect(dd.classList.contains("d-none")).toBe(true);
  expect(dd.children.length).toBe(0);
  expect(input.getAttribute("aria-expanded")).toBe("false");
  expect(input.hasAttribute("aria-activedescendant")).toBe(false);
}

// --- T-01: request timing -------------------------------------------------------------------

describe("request timing", () => {
  it("requests nothing before 150 ms of quiet and exactly once at 150 ms", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    typeText(input, "he");
    await vi.advanceTimersByTimeAsync(DEBOUNCE_MS - 1);
    expect(suggestCalls()).toHaveLength(0);
    expect(isShown(dd)).toBe(false);
    await vi.advanceTimersByTimeAsync(1);
    expect(suggestCalls()).toHaveLength(1);
    expect(texts(dd)).toEqual(["a"]);
  });

  it("requests only the last text when the user keeps typing, restarting the wait on every key", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    typeText(input, "h");
    await vi.advanceTimersByTimeAsync(100);
    typeText(input, "he");
    await vi.advanceTimersByTimeAsync(100); // 200 ms after the first key, but only 100 ms after the last
    expect(suggestCalls()).toHaveLength(0);
    typeText(input, "hel");
    await vi.advanceTimersByTimeAsync(DEBOUNCE_MS);
    expect(suggestCalls()).toHaveLength(1);
    expect(lastParams().q).toBe("hel");
  });

  it("suggests from a single character", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "h");
    expect(suggestCalls()).toHaveLength(1);
    expect(lastParams().q).toBe("h");
  });

  it.each([
    ["spaces around", "  he  ", "he"],
    ["ideographic spaces around", "\u3000he\u3000", "he"],
    ["a space inside kept", " he llo ", "he llo"],
  ])("trims the text it requests (%s)", async (_label, typed, expected) => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, typed);
    expect(lastParams().q).toBe(expected);
  });

  it.each(["", "   ", "\u3000 \t"])("an emptied box (%j) closes the list at once and requests nothing", async (blank) => {
    answer(["a", "b"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);
    expect(isShown(dd)).toBe(true);

    typeText(input, blank); // no timer is advanced: the list must not wait for the debounce
    expectClosed(input, dd);
    await vi.advanceTimersByTimeAsync(500);
    expect(suggestCalls()).toHaveLength(1);
    expectClosed(input, dd);
  });

  it("emptying the box before the debounce ends cancels the request that typing scheduled", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    typeText(input, "he");
    await vi.advanceTimersByTimeAsync(100);
    typeText(input, "  ");
    await vi.advanceTimersByTimeAsync(500);
    expect(suggestCalls()).toHaveLength(0);
    expectClosed(input, dd);
  });

  it("requests the box of the moment: text typed while a request is in flight is requested after its own 150 ms", async () => {
    const requests = holdResponses();
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    expect(requests).toHaveLength(1);
    typeText(input, "hel");
    await vi.advanceTimersByTimeAsync(DEBOUNCE_MS);
    expect(requests.map((r) => r.params.q)).toEqual(["he", "hel"]);
    requests[1].resolve(["hello"]);
    await flush();
    expect(texts(dd)).toEqual(["hello"]);
  });
});

// --- T-02: request parameters -----------------------------------------------------------------

describe("request parameters", () => {
  it("sends q, num and fn and nothing else when no filter is given", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    expect(suggestCalls()[0][0]).toBe("/suggest-words");
    expect(lastParams()).toEqual({ q: "he", num: 10, fn: ["_default", "content", "title"] });
  });

  it("reads lang and label at request time: a value changed after attach is the one that is sent", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    let lang = ["ja"];
    let label = ["lblA"];
    attachSuggest(input, dd, { lang: () => lang, label: () => label });

    await typeAndShow(input, "he");
    expect(lastParams()).toMatchObject({ lang: ["ja"], label: ["lblA"] });

    lang = ["en", "fr"];
    label = ["lblB"];
    await typeAndShow(input, "hel");
    expect(lastParams()).toMatchObject({ q: "hel", lang: ["en", "fr"], label: ["lblB"] });
  });

  it("reads a getter property on every request, as the home page passes its language", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    let current = ["ja"];
    attachSuggest(input, dd, { get lang() { return current; } });
    await typeAndShow(input, "he");
    expect(lastParams().lang).toEqual(["ja"]);
    current = ["en"];
    await typeAndShow(input, "hel");
    expect(lastParams().lang).toEqual(["en"]);
  });

  it("sends an array that was given as it is", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd, { lang: ["ja"], label: ["lblA", "lblB"] });
    await typeAndShow(input, "he");
    expect(lastParams()).toMatchObject({ lang: ["ja"], label: ["lblA", "lblB"] });
  });

  it.each([
    ["an empty array", () => []],
    ["undefined", () => undefined],
    ["null", () => null],
    ["a string", () => "ja"],
  ])("does not send lang or label while the value is %s", async (_label, value) => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd, { lang: value, label: value });
    await typeAndShow(input, "he");
    expect(lastParams()).not.toHaveProperty("lang");
    expect(lastParams()).not.toHaveProperty("label");
  });

  it("sends only the filter that has a value", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd, { lang: () => [], label: () => ["lblA"] });
    await typeAndShow(input, "he");
    expect(lastParams()).toEqual({ q: "he", num: 10, fn: ["_default", "content", "title"], label: ["lblA"] });
  });

  it("uses the current filters for a request an arrow key starts too", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    let label = ["lblA"];
    attachSuggest(input, dd, { label: () => label });
    label = ["lblB"];
    input.value = "he";
    pressKey(input, "ArrowDown");
    await flush();
    expect(lastParams().label).toEqual(["lblB"]);
  });
});

// --- T-03: candidates, no candidate, API error, HTML --------------------------------------------

describe("candidates", () => {
  it("renders them in the order and with the text the API sent", async () => {
    answer(["zeta", "alpha", "Mid dle"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);
    expect(texts(dd)).toEqual(["zeta", "alpha", "Mid dle"]);
    expect(isShown(dd)).toBe(true);
  });

  it.each([
    ["an empty list", { suggest_words: [] }],
    ["no suggest_words", {}],
  ])("closes the list when the API has no candidate (%s)", async (_label, body) => {
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    answer(["a"]);
    await typeAndShow(input, "he");
    expect(isShown(dd)).toBe(true);

    api.get.mockImplementation(async () => body);
    await typeAndShow(input, "hex");
    expectClosed(input, dd);
  });

  it("stays closed on the first response without a candidate", async () => {
    api.get.mockImplementation(async () => ({ suggest_words: [] }));
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);
    expectClosed(input, dd);
  });

  it("does nothing visible when the API fails, and the next input is served again", async () => {
    api.get.mockRejectedValue(new Error("boom"));
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    expect(suggestCalls()).toHaveLength(1);
    expectClosed(input, dd);

    // The failure does not block the search box: Enter is still left to the form, and typing goes on.
    expect(pressKey(input, "Enter").defaultPrevented).toBe(false);
    answer(["recovered"]);
    await typeAndShow(input, "hel");
    expect(texts(dd)).toEqual(["recovered"]);
  });

  it("shows a candidate that contains HTML as text and runs nothing", async () => {
    const hostile = [
      '<img src=x onerror="window.__suggestXss = 1">',
      "<script>window.__suggestXss = 2</script>",
      "<b>bold</b> & more",
    ];
    answer(hostile);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);
    await vi.advanceTimersByTimeAsync(0);

    expect(texts(dd)).toEqual(hostile);
    expect(dd.querySelector("img, script, b")).toBeNull();
    expect([...dd.querySelectorAll(".candidate-text")].map((el) => el.children.length)).toEqual([0, 0, 0]);
    expect(window.__suggestXss).toBeUndefined();
  });

  it("puts the text of a chosen HTML candidate into the box as it is", async () => {
    answer(['<img src=x onerror="window.__suggestXss = 3">']);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);
    items(dd)[0].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
    expect(input.value).toBe('<img src=x onerror="window.__suggestXss = 3">');
    expect(document.querySelector("img")).toBeNull();
    expect(window.__suggestXss).toBeUndefined();
  });
});

// --- confirming a candidate -------------------------------------------------------------------

describe("confirming a candidate", () => {
  it("with submitOnSelect: fills the box, closes the list, and submits the form once", async () => {
    answer(["picked", "other"]);
    const { form, input, dd } = mountBox();
    const submits = [];
    form.addEventListener("submit", (ev) => {
      ev.preventDefault();
      submits.push({ value: input.value, listWasShown: isShown(dd) });
    });
    attachSuggest(input, dd, { submitOnSelect: true });
    await typeAndShow(input);

    items(dd)[0].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
    await vi.advanceTimersByTimeAsync(1000); // nothing comes back later
    expect(submits).toEqual([{ value: "picked", listWasShown: false }]);
    expectClosed(input, dd);
  });

  it("without submitOnSelect: fills the box, keeps the focus there and submits nothing", async () => {
    answer(["picked"]);
    const { form, input, dd } = mountBox();
    const submitted = vi.fn((ev) => ev.preventDefault());
    form.addEventListener("submit", submitted);
    attachSuggest(input, dd);
    input.focus();
    await typeAndShow(input);

    items(dd)[0].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
    await vi.advanceTimersByTimeAsync(1000);
    expect(input.value).toBe("picked");
    expect(document.activeElement).toBe(input);
    expect(submitted).not.toHaveBeenCalled();
    expectClosed(input, dd);
  });

  it("keeps the mousedown from taking the focus away from the box", async () => {
    answer(["picked"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);
    const down = new MouseEvent("mousedown", { bubbles: true, cancelable: true });
    items(dd)[0].dispatchEvent(down);
    expect(down.defaultPrevented).toBe(true);
  });
});

// --- T-05: IME key detection ------------------------------------------------------------------

describe("createSuggestProvider", () => {
  it.each([
    ["input", "he", true],
    ["ArrowDown", "he", true],
    ["ArrowUp", "he", true],
    ["click", "he", false],
    ["input", "", false],
    ["ArrowDown", "", false],
  ])("accepts %s with query %j: %s", (trigger, query, expected) => {
    expect(createSuggestProvider().accepts({ trigger, query })).toBe(expected);
  });

  it("marks its candidates with the magnifying glass", async () => {
    answer(["hello"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);

    const [item] = items(dd);
    expect(item.querySelector("i.fa-solid.fa-magnifying-glass").getAttribute("aria-hidden")).toBe("true");
    expect(item.querySelector(".visually-hidden").textContent).toBe("aria.search_suggestions");
  });

  it("turns the suggest words into candidates", async () => {
    api.get.mockResolvedValue({ suggest_words: [{ text: "hello" }, {}] });
    await expect(createSuggestProvider().fetch("he")).resolves.toEqual([
      { type: "suggest", text: "hello", summary: "" },
      { type: "suggest", text: "", summary: "" },
    ]);
  });
});

describe("isImeKey", () => {
  it.each([
    [{ isComposing: true }, true],
    [{ keyCode: 229 }, true],
    [{ isComposing: true, keyCode: 229 }, true],
    [{ isComposing: false, keyCode: 13 }, false],
    [{}, false],
  ])("%o → %s", (init, expected) => {
    expect(isImeKey(new KeyboardEvent("keydown", { key: "Enter", ...init }))).toBe(expected);
  });
});

// --- T-06: responses that arrive in the wrong order ----------------------------------------------

describe("responses out of order", () => {
  it("shows only the answer of the latest text when the older one arrives last", async () => {
    const requests = holdResponses();
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    await typeAndShow(input, "hel");
    expect(requests.map((r) => r.params.q)).toEqual(["he", "hel"]);

    requests[1].resolve(["newer"]);
    await flush();
    expect(texts(dd)).toEqual(["newer"]);
    requests[0].resolve(["older"]);
    await flush();
    expect(texts(dd)).toEqual(["newer"]);
    expect(isShown(dd)).toBe(true);
  });

  it("does not show the answer of the older text while the newer one is still on the way", async () => {
    const requests = holdResponses();
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    await typeAndShow(input, "hel");

    requests[0].resolve(["older"]);
    await flush();
    expectClosed(input, dd);
    requests[1].resolve(["newer"]);
    await flush();
    expect(texts(dd)).toEqual(["newer"]);
  });

  it("does not let an older answer overwrite the box or the list the newer answer made", async () => {
    const requests = holdResponses();
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    await typeAndShow(input, "hel");
    requests[1].resolve(["newer1", "newer2"]);
    await flush();
    pressKey(input, "ArrowDown");
    expect(input.value).toBe("newer1");

    requests[0].resolve(["older"]);
    await flush();
    expect(input.value).toBe("newer1");
    expect(texts(dd)).toEqual(["newer1", "newer2"]);
    expect(items(dd)[0].classList.contains("active")).toBe(true);
  });

  it("an error of the older request does not close the list of the newer one", async () => {
    const requests = holdResponses();
    const { input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    await typeAndShow(input, "hel");
    requests[1].resolve(["newer"]);
    await flush();
    requests[0].reject(new Error("late failure"));
    await flush();
    expect(texts(dd)).toEqual(["newer"]);
    expect(isShown(dd)).toBe(true);
  });
});

// --- T-07: cancelling work that is no longer wanted ------------------------------------------

const CANCELLERS = {
  Escape: { cancel: ({ input }) => pressKey(input, "Escape") },
  blur: { cancel: ({ input }) => input.blur() },
  "close()": { cancel: ({ controller }) => controller.close() },
};

describe.each(Object.entries(CANCELLERS))("%s", (_name, { cancel }) => {
  function setup() {
    const box = mountBox();
    const controller = attachSuggest(box.input, box.dd);
    box.input.focus(); // blur() only acts on a box that has the focus
    return { ...box, controller };
  }

  it("while the debounce is waiting: the request is never made", async () => {
    answer(["a"]);
    const box = setup();
    typeText(box.input, "he");
    await vi.advanceTimersByTimeAsync(100);
    cancel(box);
    await vi.advanceTimersByTimeAsync(1000);
    expect(suggestCalls()).toHaveLength(0);
    expectClosed(box.input, box.dd);
  });

  it("while the request is in flight: its response does not open the list", async () => {
    const requests = holdResponses();
    const box = setup();
    await typeAndShow(box.input, "he");
    expect(requests).toHaveLength(1);
    cancel(box);
    requests[0].resolve(["late"]);
    await vi.advanceTimersByTimeAsync(1000);
    expectClosed(box.input, box.dd);
  });

  it("does not stop the next input from being suggested", async () => {
    const requests = holdResponses();
    const box = setup();
    await typeAndShow(box.input, "he");
    cancel(box);
    box.input.focus();
    await typeAndShow(box.input, "hel");
    expect(requests).toHaveLength(2);
    requests[0].resolve(["late"]);
    requests[1].resolve(["fresh"]);
    await flush();
    expect(texts(box.dd)).toEqual(["fresh"]);
  });
});

describe("close()", () => {
  it("closes an open list: hidden, emptied, collapsed, no selection left", async () => {
    answer(["a", "b"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    expect(input.getAttribute("aria-activedescendant")).not.toBeNull();

    controller.close();
    expectClosed(input, dd);
  });

  it("can be called on a list that is not open, and the box works afterwards", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    expect(() => { controller.close(); controller.close(); }).not.toThrow();
    await typeAndShow(input);
    expect(texts(dd)).toEqual(["a"]);
  });

  it("leaves the box as the user last saw it, also with a candidate written into it", async () => {
    answer(["a", "b"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    await typeAndShow(input, "he");
    pressKey(input, "ArrowDown");
    expect(input.value).toBe("a");
    controller.close(); // a submit or a route change: the box is not touched
    expect(input.value).toBe("a");
  });
});

// --- T-08: blur and refocus ---------------------------------------------------------------------

describe("blur", () => {
  async function shownAndFocused(box, text = "he") {
    box.input.focus();
    await typeAndShow(box.input, text);
    expect(isShown(box.dd)).toBe(true);
  }

  it("keeps the list for 150 ms after the box is left (a click on a candidate must get in first), then closes it", async () => {
    answer(["a"]);
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    await shownAndFocused(box);

    box.input.blur();
    await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS - 1);
    expect(isShown(box.dd)).toBe(true);
    await vi.advanceTimersByTimeAsync(1);
    expectClosed(box.input, box.dd);
  });

  it("does not close the list when the box gets the focus back within 150 ms", async () => {
    answer(["a"]);
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    await shownAndFocused(box);

    box.input.blur();
    await vi.advanceTimersByTimeAsync(100);
    box.input.focus();
    await vi.advanceTimersByTimeAsync(1000);
    expect(texts(box.dd)).toEqual(["a"]);
    expect(isShown(box.dd)).toBe(true);
    expect(box.input.getAttribute("aria-expanded")).toBe("true");
  });

  it("does not close when the box already has the focus again at the moment the timer fires", async () => {
    answer(["a"]);
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    await shownAndFocused(box);

    box.input.dispatchEvent(new Event("blur")); // a blur that left the focus where it was
    expect(document.activeElement).toBe(box.input);
    await vi.advanceTimersByTimeAsync(1000);
    expect(isShown(box.dd)).toBe(true);
  });

  it("closes the list when the tab or window was switched: blur fires, the input stays the activeElement, the page has lost the focus", async () => {
    answer(["a"]);
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    await shownAndFocused(box);

    const hasFocus = vi.spyOn(document, "hasFocus").mockReturnValue(false);
    try {
      box.input.dispatchEvent(new Event("blur")); // what the browser does on a tab/window switch
      expect(document.activeElement).toBe(box.input);
      await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS - 1);
      expect(isShown(box.dd)).toBe(true);
      await vi.advanceTimersByTimeAsync(1);
      expectClosed(box.input, box.dd);
    } finally {
      hasFocus.mockRestore();
    }
  });

  it("a list opened again after coming back from another tab stays open", async () => {
    answer(["a"]);
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    await shownAndFocused(box);

    const hasFocus = vi.spyOn(document, "hasFocus").mockReturnValue(false);
    try {
      box.input.dispatchEvent(new Event("blur"));
      await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS);
      expectClosed(box.input, box.dd);
    } finally {
      hasFocus.mockRestore();
    }
    box.input.dispatchEvent(new Event("focus")); // back on the page
    await typeAndShow(box.input, "hel");
    await vi.advanceTimersByTimeAsync(1000);
    expect(isShown(box.dd)).toBe(true);
  });

  it("a candidate shown after the refocus is not closed by the timer of the earlier blur", async () => {
    answer(["first"]);
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    await shownAndFocused(box);

    box.input.blur();
    await vi.advanceTimersByTimeAsync(100);
    box.input.focus();
    answer(["second"]);
    await typeAndShow(box.input, "hel"); // the old timer's 150 ms are over in the middle of this
    expect(texts(box.dd)).toEqual(["second"]);
    await vi.advanceTimersByTimeAsync(1000);
    expect(texts(box.dd)).toEqual(["second"]);
    expect(isShown(box.dd)).toBe(true);
  });

  it("a second blur restarts the wait: the first blur's timer does not close the list early", async () => {
    answer(["a"]);
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    await shownAndFocused(box);

    box.input.blur(); // t = 0: would close at 150
    await vi.advanceTimersByTimeAsync(100);
    box.input.focus();
    await vi.advanceTimersByTimeAsync(40);
    box.input.blur(); // t = 140: closes at 290
    await vi.advanceTimersByTimeAsync(100); // t = 240: the first timer's 150 ms have passed
    expect(isShown(box.dd)).toBe(true);
    await vi.advanceTimersByTimeAsync(50); // t = 290
    expectClosed(box.input, box.dd);
  });

  it("an answer that arrives after the blur does not open the list again", async () => {
    const requests = holdResponses();
    const box = mountBox();
    attachSuggest(box.input, box.dd);
    box.input.focus();
    await typeAndShow(box.input);
    box.input.blur();
    requests[0].resolve(["late"]);
    await vi.advanceTimersByTimeAsync(1000);
    expectClosed(box.input, box.dd);
  });

  it("two boxes have timers of their own: leaving one does not close the other", async () => {
    answer(["a"]);
    const boxA = mountBox("boxa");
    const boxB = mountBox("boxb");
    attachSuggest(boxA.input, boxA.dd);
    attachSuggest(boxB.input, boxB.dd);
    boxA.input.focus();
    await typeAndShow(boxA.input);
    boxB.input.focus(); // A is left at t = 0 (its timer closes it at 150)
    await typeAndShow(boxB.input); // t = 150
    expect(isShown(boxB.dd)).toBe(true);
    expectClosed(boxA.input, boxA.dd);

    // B is left now; the timer of A (long over) must not close it early, and B's own timer must.
    boxB.input.blur();
    await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS - 1);
    expect(isShown(boxB.dd)).toBe(true);
    await vi.advanceTimersByTimeAsync(1);
    expectClosed(boxB.input, boxB.dd);
  });

  it("the timer of one box does not close the list another box has shown meanwhile", async () => {
    answer(["a"]);
    const boxA = mountBox("boxa");
    const boxB = mountBox("boxb");
    attachSuggest(boxA.input, boxA.dd);
    attachSuggest(boxB.input, boxB.dd);
    boxA.input.focus();
    await typeAndShow(boxA.input); // t = 150
    boxB.input.focus(); // A is left: closes at t = 300
    await vi.advanceTimersByTimeAsync(100);
    typeText(boxB.input, "hel"); // B suggests at t = 400
    await vi.advanceTimersByTimeAsync(50); // t = 300: A closes
    expectClosed(boxA.input, boxA.dd);
    await vi.advanceTimersByTimeAsync(100); // B's answer is shown
    expect(texts(boxB.dd)).toEqual(["a"]);
    await vi.advanceTimersByTimeAsync(1000);
    expect(texts(boxB.dd)).toEqual(["a"]);
  });
});

// --- T-12: several boxes, destroy() ------------------------------------------------------------

describe("several boxes on one page", () => {
  it("keep their own request, list and selection", async () => {
    const requests = holdResponses();
    const boxA = mountBox("boxa");
    const boxB = mountBox("boxb");
    attachSuggest(boxA.input, boxA.dd);
    attachSuggest(boxB.input, boxB.dd);

    typeText(boxA.input, "aa");
    typeText(boxB.input, "bb");
    await vi.advanceTimersByTimeAsync(DEBOUNCE_MS);
    expect(requests.map((r) => r.params.q).sort()).toEqual(["aa", "bb"]);

    // B's request is answered first; A's is still in flight and must not have been invalidated by B.
    requests.find((r) => r.params.q === "bb").resolve(["b1", "b2"]);
    await flush();
    expect(texts(boxB.dd)).toEqual(["b1", "b2"]);
    expect(isShown(boxA.dd)).toBe(false);
    requests.find((r) => r.params.q === "aa").resolve(["a1"]);
    await flush();
    expect(texts(boxA.dd)).toEqual(["a1"]);
    expect(texts(boxB.dd)).toEqual(["b1", "b2"]);

    pressKey(boxA.input, "ArrowDown");
    expect(boxA.input.value).toBe("a1");
    expect(boxB.input.value).toBe("bb");
    expect(boxB.dd.querySelector(".active")).toBeNull();
    expect(boxB.input.hasAttribute("aria-activedescendant")).toBe(false);

    pressKey(boxA.input, "Escape");
    expectClosed(boxA.input, boxA.dd);
    expect(texts(boxB.dd)).toEqual(["b1", "b2"]);
    expect(isShown(boxB.dd)).toBe(true);
  });

  it("a debounce of one box is not restarted or cancelled by typing in the other", async () => {
    answer(["x"]);
    const boxA = mountBox("boxa");
    const boxB = mountBox("boxb");
    attachSuggest(boxA.input, boxA.dd);
    attachSuggest(boxB.input, boxB.dd);
    typeText(boxA.input, "aa");
    await vi.advanceTimersByTimeAsync(100);
    typeText(boxB.input, "bb");
    await vi.advanceTimersByTimeAsync(50); // A's 150 ms are over, B's are not
    expect(suggestCalls().map((c) => c[1].q)).toEqual(["aa"]);
    await vi.advanceTimersByTimeAsync(100);
    expect(suggestCalls().map((c) => c[1].q)).toEqual(["aa", "bb"]);
  });

  it("closing one controller leaves the other box alone", async () => {
    answer(["x"]);
    const boxA = mountBox("boxa");
    const boxB = mountBox("boxb");
    const controllerA = attachSuggest(boxA.input, boxA.dd);
    attachSuggest(boxB.input, boxB.dd);
    await typeAndShow(boxA.input);
    await typeAndShow(boxB.input);
    controllerA.close();
    expectClosed(boxA.input, boxA.dd);
    expect(texts(boxB.dd)).toEqual(["x"]);
  });
});

describe("destroy()", () => {
  it("closes the list and drops a request in flight", async () => {
    const requests = holdResponses();
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    await typeAndShow(input);
    controller.destroy();
    requests[0].resolve(["late"]);
    await vi.advanceTimersByTimeAsync(1000);
    expectClosed(input, dd);
  });

  it("drops a request that typing had only scheduled", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    typeText(input, "he");
    controller.destroy();
    await vi.advanceTimersByTimeAsync(1000);
    expect(suggestCalls()).toHaveLength(0);
    expectClosed(input, dd);
  });

  it("removes the listeners: typing, keys, blur and the mouse no longer do anything", async () => {
    answer(["a", "b"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    controller.destroy();

    typeText(input, "he");
    await vi.advanceTimersByTimeAsync(1000);
    expect(suggestCalls()).toHaveLength(0);

    const arrow = pressKey(input, "ArrowDown");
    await flush();
    expect(arrow.defaultPrevented).toBe(false);
    expect(suggestCalls()).toHaveLength(0);
    expect(isShown(dd)).toBe(false);

    // A list that was put there by someone else is not selected by the mouse any more.
    const li = document.createElement("li");
    li.className = "list-group-item";
    dd.append(li);
    dd.classList.remove("d-none");
    li.dispatchEvent(new MouseEvent("mousemove", { bubbles: true }));
    expect(li.classList.contains("active")).toBe(false);
    input.focus();
    input.blur();
    await vi.advanceTimersByTimeAsync(1000);
    expect(isShown(dd)).toBe(true); // the blur no longer closes it either
  });

  it("can be called twice, and close() after it does not throw", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    controller.destroy();
    expect(() => { controller.destroy(); controller.close(); }).not.toThrow();

    // close() after destroy() leaves the box closed, and does not bring anything back.
    expectClosed(input, dd);
    await vi.advanceTimersByTimeAsync(1000);
    expectClosed(input, dd);
  });

  it("a blur that is waiting to close the list at destroy time does no harm", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    input.focus();
    await typeAndShow(input);
    input.blur();
    controller.destroy();
    await expect(vi.advanceTimersByTimeAsync(1000)).resolves.not.toThrow();
    expectClosed(input, dd);
  });

  it("the blur that was waiting when the box was destroyed does not close the list of the next attach", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    const controller = attachSuggest(input, dd);
    input.focus();
    await typeAndShow(input);
    input.blur(); // the list of the old attach would close in BLUR_CLOSE_MS
    controller.destroy();

    attachSuggest(input, dd);
    await vi.advanceTimersByTimeAsync(100);
    pressKey(input, "ArrowDown"); // opens the list at once, inside the old blur wait
    await flush();
    expect(texts(dd)).toEqual(["a"]);

    await vi.advanceTimersByTimeAsync(1000);
    expect(texts(dd)).toEqual(["a"]);
    expect(isShown(dd)).toBe(true);
    expect(input.getAttribute("aria-expanded")).toBe("true");
  });

  it("the same box can be attached again afterwards and then listens exactly once", async () => {
    answer(["a"]);
    const { input, dd } = mountBox();
    attachSuggest(input, dd).destroy();

    const again = attachSuggest(input, dd, { lang: () => ["ja"] });
    await typeAndShow(input);
    expect(suggestCalls()).toHaveLength(1);
    expect(lastParams().lang).toEqual(["ja"]);
    expect(texts(dd)).toEqual(["a"]);

    pressKey(input, "ArrowDown");
    expect(input.value).toBe("a");
    again.close();
    expectClosed(input, dd);
  });

  it("the controller of an earlier attach does not touch the box of the new one", async () => {
    const requests = holdResponses();
    const { input, dd } = mountBox();
    const first = attachSuggest(input, dd);
    await typeAndShow(input, "he"); // request 0 of the first attach is in flight
    first.destroy();
    attachSuggest(input, dd);
    await typeAndShow(input, "hel");
    requests[1].resolve(["current"]);
    await flush();
    requests[0].resolve(["stale"]);
    await flush();
    expect(texts(dd)).toEqual(["current"]);
  });
});

describe("close() of a destroyed controller", () => {
  it("does not close the list of the next attach on the same box", async () => {
    answer(["current"]);
    const { input, dd } = mountBox();
    const first = attachSuggest(input, dd);
    first.destroy();
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    expect(texts(dd)).toEqual(["current"]);

    first.close();
    expect(texts(dd)).toEqual(["current"]);
    expect(isShown(dd)).toBe(true);
    expect(input.getAttribute("aria-expanded")).toBe("true");
  });
});

describe("a box that left the document", () => {
  it("is not updated by a response that arrives after it was removed", async () => {
    const requests = holdResponses();
    const { form, input, dd } = mountBox();
    attachSuggest(input, dd);
    await typeAndShow(input);
    form.remove(); // the screen was rebuilt
    expect(input.isConnected).toBe(false);

    requests[0].resolve(["late"]);
    await vi.advanceTimersByTimeAsync(1000);
    expect(dd.children.length).toBe(0);
    expect(dd.classList.contains("d-none")).toBe(true);
    expect(input.getAttribute("aria-expanded")).toBe("false");
  });
});

// --- T-13: ARIA ---------------------------------------------------------------------------------

describe("ARIA state", () => {
  const selectedOptions = (dd) => items(dd).filter((li) => li.getAttribute("aria-selected") === "true");

  it("a shown list: expanded box, options with unique ids of this box, none selected", async () => {
    answer(["a", "b", "c"]);
    const { input, dd } = mountBox("q1");
    attachSuggest(input, dd);
    await typeAndShow(input);

    expect(input.getAttribute("aria-expanded")).toBe("true");
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(items(dd).map((li) => li.getAttribute("role"))).toEqual(["option", "option", "option"]);
    expect(items(dd).map((li) => li.id)).toEqual(["q1-suggest-0", "q1-suggest-1", "q1-suggest-2"]);
    expect(items(dd).map((li) => li.getAttribute("aria-selected"))).toEqual(["false", "false", "false"]);
  });

  it("ids are unique over the page when there are several boxes", async () => {
    answer(["a", "b"]);
    const boxA = mountBox("boxa");
    const boxB = mountBox("boxb");
    attachSuggest(boxA.input, boxA.dd);
    attachSuggest(boxB.input, boxB.dd);
    await typeAndShow(boxA.input);
    await typeAndShow(boxB.input);

    const ids = [...items(boxA.dd), ...items(boxB.dd)].map((li) => li.id);
    expect(new Set(ids).size).toBe(4);
    pressKey(boxB.input, "ArrowDown");
    expect(boxB.input.getAttribute("aria-activedescendant")).toBe("boxb-suggest-0");
    expect(document.getElementById("boxb-suggest-0").parentElement).toBe(boxB.dd);
  });

  it("the selection and aria-activedescendant follow the arrow keys and always name a candidate of the list", async () => {
    answer(["a", "b"]);
    const { input, dd } = mountBox("q1");
    attachSuggest(input, dd);
    await typeAndShow(input);

    for (const [key, expectedId] of [["ArrowDown", "q1-suggest-0"], ["ArrowDown", "q1-suggest-1"], ["ArrowUp", "q1-suggest-0"]]) {
      pressKey(input, key);
      expect(input.getAttribute("aria-activedescendant")).toBe(expectedId);
      const target = document.getElementById(expectedId);
      expect(dd.contains(target)).toBe(true);
      expect(selectedOptions(dd)).toEqual([target]);
      expect(target.classList.contains("active")).toBe(true);
    }
    pressKey(input, "ArrowUp"); // before the first: nothing selected
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(selectedOptions(dd)).toEqual([]);
  });

  it("a candidate the mouse selects is announced the same way", async () => {
    answer(["a", "b"]);
    const { input, dd } = mountBox("q1");
    attachSuggest(input, dd);
    await typeAndShow(input);
    items(dd)[1].dispatchEvent(new MouseEvent("mousemove", { bubbles: true }));
    expect(input.getAttribute("aria-activedescendant")).toBe("q1-suggest-1");
    expect(selectedOptions(dd)).toEqual([items(dd)[1]]);
    dd.dispatchEvent(new MouseEvent("mouseleave"));
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(selectedOptions(dd)).toEqual([]);
  });

  it("a response that replaces the list leaves nothing selected and no reference to a candidate that is gone", async () => {
    answer(["a", "b"]);
    const { input, dd } = mountBox("q1");
    attachSuggest(input, dd);
    await typeAndShow(input, "he");
    pressKey(input, "ArrowDown");
    const replaced = items(dd)[0];
    expect(input.getAttribute("aria-activedescendant")).toBe("q1-suggest-0");

    answer(["c", "d", "e"]);
    await typeAndShow(input, "hel");
    expect(replaced.isConnected).toBe(false);
    expect(items(dd)).toHaveLength(3);
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(selectedOptions(dd)).toEqual([]);
    expect(input.getAttribute("aria-expanded")).toBe("true");
  });

  it.each([
    ["Escape", ({ input }) => pressKey(input, "Escape")],
    ["a click on a candidate", ({ dd }) => items(dd)[1].dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }))],
    ["Enter on a selected candidate", ({ input }) => pressKey(input, "Enter")],
    ["Tab on a selected candidate", ({ input }) => pressKey(input, "Tab")],
    ["blur", ({ input }) => input.blur()],
    ["close()", ({ controller }) => controller.close()],
    ["an empty response", () => api.get.mockImplementation(async () => ({ suggest_words: [] }))],
    ["an emptied box", ({ input }) => typeText(input, "")],
  ])("closing the list by %s leaves no expanded state, selection or reference to a removed candidate", async (name, close) => {
    answer(["a", "b"]);
    const { input, dd } = mountBox("q1");
    const controller = attachSuggest(input, dd);
    input.focus();
    await typeAndShow(input);
    pressKey(input, "ArrowDown"); // the candidate the closing has to forget
    const removedIds = items(dd).map((li) => li.id);
    expect(input.getAttribute("aria-activedescendant")).toBe("q1-suggest-0");

    close({ input, dd, controller });
    if (name === "an empty response") {
      typeText(input, "hex"); // the list is closed by the answer of the next request
      await vi.advanceTimersByTimeAsync(DEBOUNCE_MS);
    }
    if (name === "blur") await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS);
    await flush();

    expect(input.getAttribute("aria-expanded")).toBe("false");
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(dd.children.length).toBe(0);
    removedIds.forEach((id) => expect(document.getElementById(id)).toBeNull());
  });

  it("an arrow-key selection is dropped when the box is left (blur), as aria-selected and aria-activedescendant", async () => {
    answer(["a", "b"]);
    const { input, dd } = mountBox("q1");
    attachSuggest(input, dd);
    input.focus();
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    input.blur();
    // Between the blur and the close 150 ms later the list is still there, but nothing is selected.
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
    expect(selectedOptions(dd)).toEqual([]);
    expect(isShown(dd)).toBe(true);
  });
});
