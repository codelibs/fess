// SPDX-License-Identifier: Apache-2.0
// Unit tests for candidates.js, the controller of the candidate dropdown. It runs with fake providers:
// a fetch is answered at once or held until the test settles it, which makes the order of the
// responses explicit. Timers are fake.

import { describe, it, expect, beforeEach, afterEach, vi } from "vitest";
import { resetDom } from "../../helpers/dom.js";
import { attachCandidates, isImeKey } from "../../../../main/webapp/themes/bootstrap/assets/candidates.js";

const DEBOUNCE_MS = 150;
const BLUR_CLOSE_MS = 150;

beforeEach(() => {
  vi.useFakeTimers();
  resetDom();
});
afterEach(() => {
  vi.useRealTimers();
  resetDom();
});

// --- helpers -----------------------------------------------------------------------------------

function mountBox() {
  const input = document.createElement("input");
  input.id = "q";
  input.type = "search";
  input.setAttribute("aria-expanded", "false");
  const dd = document.createElement("ul");
  dd.className = "d-none";
  dd.setAttribute("role", "listbox");
  document.body.append(input, dd);
  return { input, dd };
}

const candidatesOf = (type, words) => words.map((text) => ({ type, text, summary: "" }));

/**
 * A provider that accepts what `accepts` says and answers with `words`. `words` can be replaced
 * between requests.
 */
function fakeProvider(type, words, { debounceMs = DEBOUNCE_MS, accepts = () => true } = {}) {
  const provider = {
    icon: "fa-solid fa-" + type,
    labelKey: "label." + type,
    type,
    debounceMs,
    words,
    accepts: vi.fn(accepts),
    fetch: vi.fn(async () => candidatesOf(type, provider.words)),
    choose: vi.fn(),
  };
  return provider;
}

/** Like the search history: offered on a click or ArrowDown in an empty box only. */
const emptyBoxProvider = (words) => fakeProvider("history", words, {
  debounceMs: 0,
  accepts: ({ trigger, query }) => query === "" && (trigger === "click" || trigger === "ArrowDown"),
});

/** Like the suggest: offered for text in the box. */
const textProvider = (words) => fakeProvider("suggest", words, {
  accepts: ({ trigger, query }) => query !== "" && trigger !== "click",
});

const queriesOf = (provider) => provider.fetch.mock.calls.map(([query]) => query);

/** Every fetch of `provider` stays open until requests[n].resolve(words) / .reject(). */
function holdResponses(provider) {
  const requests = [];
  provider.fetch.mockImplementation((query, { signal }) => new Promise((resolve, reject) => {
    requests.push({
      query,
      signal,
      resolve: (words) => resolve(candidatesOf(provider.type, words)),
      reject: () => reject(new Error("down")),
    });
  }));
  return requests;
}

function setup(providers, options) {
  const box = mountBox();
  const controller = attachCandidates(box.input, box.dd, providers, options);
  box.input.focus(); // blur() only acts on a box that has the focus
  return { ...box, controller };
}

const flush = () => vi.advanceTimersByTimeAsync(0);

function typeText(input, text) {
  input.value = text;
  input.dispatchEvent(new Event("input"));
}

async function typeAndShow(input, text = "he") {
  typeText(input, text);
  await vi.advanceTimersByTimeAsync(DEBOUNCE_MS);
}

function pressKey(input, key, init = {}) {
  const ev = new KeyboardEvent("keydown", { key, bubbles: true, cancelable: true, ...init });
  input.dispatchEvent(ev);
  return ev;
}

const click = (input) => input.dispatchEvent(new MouseEvent("click", { bubbles: true }));
const mouse = (target, type) => {
  const ev = new MouseEvent(type, { bubbles: true, cancelable: true });
  target.dispatchEvent(ev);
  return ev;
};

const items = (dd) => [...dd.querySelectorAll("li")];
const texts = (dd) => items(dd).map((li) => li.querySelector(".candidate-text").textContent);
const activeFlags = (dd) => items(dd).map((li) => li.classList.contains("active"));
const isShown = (dd) => !dd.classList.contains("d-none");

function expectClosed(input, dd) {
  expect(isShown(dd)).toBe(false);
  expect(dd.children.length).toBe(0);
  expect(input.getAttribute("aria-expanded")).toBe("false");
  expect(input.hasAttribute("aria-activedescendant")).toBe(false);
}

// --- one list from several providers -------------------------------------------------------------

describe("one list from several providers", () => {
  it("shows the candidates in the order of the providers, with unique ids, whatever answers first", async () => {
    const first = fakeProvider("history", []);
    const second = fakeProvider("suggest", []);
    const firstRequests = holdResponses(first);
    const secondRequests = holdResponses(second);
    const { input, dd } = setup([first, second]);
    await typeAndShow(input);

    secondRequests[0].resolve(["s1"]);
    await flush();
    expect(isShown(dd)).toBe(false); // waits for every provider
    firstRequests[0].resolve(["h1", "h2"]);
    await flush();

    expect(texts(dd)).toEqual(["h1", "h2", "s1"]);
    expect(items(dd).map((li) => li.id)).toEqual(["q-history-0", "q-history-1", "q-suggest-2"]);
    expect(items(dd).map((li) => li.dataset.candidateType)).toEqual(["history", "history", "suggest"]);
    expect(items(dd).every((li) => li.getAttribute("role") === "option")).toBe(true);
    expect(input.getAttribute("aria-expanded")).toBe("true");
  });

  it("walks across the providers with the arrows, with the typed text between the last and the first", async () => {
    const { input, dd } = setup([fakeProvider("history", ["h1"]), fakeProvider("suggest", ["s1"])]);
    await typeAndShow(input);

    const walk = ["ArrowDown", "ArrowDown", "ArrowDown", "ArrowUp"].map((key) => {
      const ev = pressKey(input, key);
      expect(ev.defaultPrevented).toBe(true);
      return [input.value, input.getAttribute("aria-activedescendant")];
    });
    expect(walk).toEqual([
      ["h1", "q-history-0"],
      ["s1", "q-suggest-1"],
      ["he", null],
      ["s1", "q-suggest-1"],
    ]);
    expect(items(dd).map((li) => li.getAttribute("aria-selected"))).toEqual(["false", "true"]);
  });

  it.each(["Enter", "Tab"])("%s hands the selected candidate to the provider it came from", async (key) => {
    const history = fakeProvider("history", ["h1"]);
    const suggest = fakeProvider("suggest", ["s1"]);
    const seen = [];
    suggest.choose.mockImplementation((candidate, context) => {
      seen.push({ value: context.input.value, shown: isShown(dd) });
    });
    const { input, dd } = setup([history, suggest]);
    await typeAndShow(input);
    pressKey(input, "ArrowUp");

    expect(pressKey(input, key).defaultPrevented).toBe(true);
    expect(suggest.choose).toHaveBeenCalledWith({ type: "suggest", text: "s1", summary: "" }, { input });
    expect(history.choose).not.toHaveBeenCalled();
    expect(seen).toEqual([{ value: "s1", shown: false }]);
    expectClosed(input, dd);
  });

  it("a mousedown chooses the candidate under the pointer and keeps the focus in the box", async () => {
    const history = fakeProvider("history", ["h1"]);
    const suggest = fakeProvider("suggest", ["s1"]);
    const { input, dd } = setup([history, suggest]);
    await typeAndShow(input);

    expect(mouse(items(dd)[0], "mousedown").defaultPrevented).toBe(true);
    expect(history.choose).toHaveBeenCalledTimes(1);
    expect(suggest.choose).not.toHaveBeenCalled();
    expect(input.value).toBe("h1");
    expectClosed(input, dd);
  });

  it("shows the candidates of the providers that succeeded", async () => {
    const failing = fakeProvider("history", []);
    failing.fetch.mockRejectedValue(new Error("down"));
    const suggest = fakeProvider("suggest", ["s1"]);
    const { input, dd } = setup([failing, suggest]);
    await typeAndShow(input);
    expect(texts(dd)).toEqual(["s1"]);
    expect(items(dd)[0].querySelector(".candidate-icon").classList.contains("fa-suggest")).toBe(true);
    pressKey(input, "ArrowDown");
    pressKey(input, "Enter");
    expect(suggest.choose).toHaveBeenCalledTimes(1);
    expect(failing.choose).not.toHaveBeenCalled();
  });

  it("keeps the shown list when every provider fails for the same text", async () => {
    const provider = fakeProvider("suggest", ["s1"]);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    provider.fetch.mockRejectedValue(new Error("down"));
    await typeAndShow(input, " he ");
    expect(texts(dd)).toEqual(["s1"]);
  });

  it("closes the list of another text when every provider fails, also one that throws at once", async () => {
    const provider = fakeProvider("suggest", ["s1"]);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    provider.fetch.mockImplementation(() => { throw new Error("down"); });
    await typeAndShow(input, "hel");
    expectClosed(input, dd);
  });

  it("puts the typed text back when it closes a list the arrows were walking", async () => {
    const provider = textProvider(["s1"]);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    const requests = holdResponses(provider);
    await typeAndShow(input, "hel");
    pressKey(input, "ArrowDown");
    requests[0].reject();
    await flush();
    expect(input.value).toBe("hel");
    expectClosed(input, dd);
  });

  it("closes the list when the providers that succeeded have no candidate", async () => {
    const history = fakeProvider("history", ["h1"]);
    const suggest = fakeProvider("suggest", ["s1"]);
    const { input, dd } = setup([history, suggest]);
    await typeAndShow(input);
    history.words = [];
    suggest.words = [];
    await typeAndShow(input, "hel");
    expectClosed(input, dd);
  });

  it("fetches only from the providers that accept the trigger", async () => {
    const history = emptyBoxProvider(["h1"]);
    const suggest = textProvider(["s1"]);
    const { input, dd } = setup([history, suggest]);
    await typeAndShow(input);
    expect(history.fetch).not.toHaveBeenCalled();
    expect(suggest.fetch).toHaveBeenCalledWith("he", { signal: expect.any(AbortSignal) });

    typeText(input, "");
    click(input);
    await flush();
    expect(texts(dd)).toEqual(["h1"]);
    expect(suggest.fetch).toHaveBeenCalledTimes(1);
  });

  it.each(["ArrowDown", "ArrowUp"])("leaves %s and a scheduled request alone when no provider accepts", async (key) => {
    const provider = fakeProvider("suggest", ["s1"], { accepts: ({ trigger }) => trigger === "input" });
    const { input, dd } = setup([provider]);
    typeText(input, "he");
    expect(pressKey(input, key).defaultPrevented).toBe(false);
    click(input);
    await vi.advanceTimersByTimeAsync(DEBOUNCE_MS);
    expect(provider.fetch).toHaveBeenCalledTimes(1);
    expect(texts(dd)).toEqual(["s1"]);
  });

  it("does nothing without an input or a dropdown", () => {
    const { input, dd } = mountBox();
    expect(attachCandidates(null, dd, [])).toBeUndefined();
    expect(attachCandidates(input, null, [])).toBeUndefined();
  });
});

// --- rendering -----------------------------------------------------------------------------------

describe("rendering", () => {
  it("shows text and summary as text, and writes only the text into the box", async () => {
    const provider = fakeProvider("history", []);
    provider.fetch.mockResolvedValue([
      { type: "history", text: "<b>q</b>", summary: "<img src=x>" },
      { type: "history", text: "plain", summary: "" },
    ]);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);

    expect(texts(dd)).toEqual(["<b>q</b>", "plain"]);
    expect(items(dd)[0].querySelector(".candidate-summary").textContent).toBe("<img src=x>");
    expect(items(dd)[1].querySelector(".candidate-summary")).toBeNull();
    expect(dd.querySelector("img, b")).toBeNull();
    pressKey(input, "ArrowDown");
    expect(input.value).toBe("<b>q</b>");
  });
});

// --- kind of a candidate -------------------------------------------------------------------------

describe("the kind of a candidate", () => {
  it("is shown by the icon of its own provider and named for a screen reader", async () => {
    const { input, dd } = setup([fakeProvider("history", ["old"]), fakeProvider("suggest", ["new"])]);
    await typeAndShow(input);

    const kinds = items(dd).map((li) => {
      const icon = li.querySelector("i");
      return {
        icon: [...icon.classList],
        iconHidden: icon.getAttribute("aria-hidden"),
        label: li.querySelector(".visually-hidden").textContent,
      };
    });
    expect(kinds).toEqual([
      { icon: ["candidate-icon", "text-body-secondary", "fa-solid", "fa-history"], iconHidden: "true", label: "label.history" },
      { icon: ["candidate-icon", "text-body-secondary", "fa-solid", "fa-suggest"], iconHidden: "true", label: "label.suggest" },
    ]);
  });

  it("is a word of its own, apart from the searched text", async () => {
    const { input, dd } = setup([fakeProvider("suggest", ["hello"])]);
    await typeAndShow(input);
    expect(items(dd)[0].textContent).toBe("label.suggest hello");
  });

  it("stays out of the text written into the box", async () => {
    const { input, dd } = setup([fakeProvider("suggest", ["hello"])]);
    await typeAndShow(input);
    mouse(items(dd)[0].querySelector(".visually-hidden"), "mousedown");

    expect(input.value).toBe("hello");
  });
});

// --- request timing ------------------------------------------------------------------------------

describe("request timing", () => {
  it("waits for the longest debounce of the accepting providers after the last keystroke", async () => {
    const slow = fakeProvider("suggest", ["s1"], { debounceMs: 300 });
    const quick = fakeProvider("history", ["h1"], { debounceMs: 0 });
    const { input } = setup([quick, slow]);
    typeText(input, "h");
    await vi.advanceTimersByTimeAsync(200);
    typeText(input, "he");
    await vi.advanceTimersByTimeAsync(299);
    expect(slow.fetch).not.toHaveBeenCalled();
    expect(quick.fetch).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(1);
    expect(queriesOf(slow)).toEqual(["he"]);
    expect(queriesOf(quick)).toEqual(["he"]);
  });

  it("an arrow key does not wait, and drops the request that typing scheduled", async () => {
    const provider = textProvider(["s1"]);
    const { input } = setup([provider]);
    typeText(input, "he");
    pressKey(input, "ArrowDown");
    expect(provider.fetch).toHaveBeenCalledTimes(1);
    await vi.advanceTimersByTimeAsync(1000);
    expect(provider.fetch).toHaveBeenCalledTimes(1);
  });

  it("closes the candidates of a provider that does not accept the new text at once", async () => {
    const history = emptyBoxProvider(["h1"]);
    const suggest = textProvider(["s1"]);
    const { input, dd } = setup([history, suggest]);
    click(input);
    await flush();
    typeText(input, "h");
    expectClosed(input, dd);
  });

  it("keeps the candidates of a provider that accepts the new text until its response", async () => {
    const { input, dd } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    typeText(input, "hel");
    expect(texts(dd)).toEqual(["s1"]);
    typeText(input, "");
    expectClosed(input, dd);
  });

  it.each(["click", "ArrowDown"])("does not pile up requests on repeated %s", async (trigger) => {
    const provider = emptyBoxProvider([]);
    const requests = holdResponses(provider);
    const { input, dd } = setup([provider]);
    const act = () => (trigger === "click" ? click(input) : pressKey(input, trigger));
    act();
    act();
    act();
    expect(requests).toHaveLength(1);
    requests[0].resolve(["h1"]);
    await flush();
    expect(texts(dd)).toEqual(["h1"]);
  });

  it.each([
    ["resolves with no candidate", (request) => request.resolve([])],
    ["fails", (request) => request.reject()],
  ])("requests again on the next click once the request %s", async (_name, settle) => {
    const provider = emptyBoxProvider([]);
    const requests = holdResponses(provider);
    const { input } = setup([provider]);
    click(input);
    settle(requests[0]);
    await flush();
    click(input); // no blur or input in between
    expect(requests).toHaveLength(2);
  });

  it("starts a new request when the text changed, and drops the older one", async () => {
    const provider = textProvider([]);
    const requests = holdResponses(provider);
    const { input, dd } = setup([provider]);
    input.value = "he";
    pressKey(input, "ArrowDown");
    input.value = " he ";
    pressKey(input, "ArrowDown"); // the same text once trimmed
    input.value = "hel";
    pressKey(input, "ArrowDown");
    expect(requests.map((r) => r.query)).toEqual(["he", "hel"]);
    expect(requests.map((r) => r.signal.aborted)).toEqual([true, false]);
    requests[0].resolve(["older"]);
    await flush();
    expect(isShown(dd)).toBe(false);
    requests[1].resolve(["newer"]);
    await flush();
    expect(texts(dd)).toEqual(["newer"]);
  });

  it("starts a new request when the accepting providers changed", () => {
    let isLoggedIn = false;
    const history = fakeProvider("history", [], { accepts: () => isLoggedIn });
    const suggest = fakeProvider("suggest", []);
    holdResponses(history);
    holdResponses(suggest);
    const { input } = setup([history, suggest]);
    pressKey(input, "ArrowDown");
    isLoggedIn = true;
    pressKey(input, "ArrowDown");
    expect(suggest.fetch).toHaveBeenCalledTimes(2);
    expect(history.fetch).toHaveBeenCalledTimes(1);
  });

  it("does not request or redraw on a click on an open list", async () => {
    const provider = fakeProvider("history", ["h1"]);
    const { input, dd } = setup([provider]);
    click(input);
    await flush();
    pressKey(input, "ArrowDown");
    const shownItem = items(dd)[0];
    click(input);
    await flush();
    expect(provider.fetch).toHaveBeenCalledTimes(1);
    expect(items(dd)[0]).toBe(shownItem);
    expect(activeFlags(dd)).toEqual([true]);
  });
});

// --- arranging the entries -----------------------------------------------------------------------

describe("options.arrange", () => {
  it("decides which entries of the succeeding providers are shown, and in which order", async () => {
    const history = fakeProvider("history", ["h1"]);
    const suggest = fakeProvider("suggest", ["s1", "s2"]);
    const failing = fakeProvider("other", []);
    failing.fetch.mockRejectedValue(new Error("down"));
    const arrange = vi.fn((entries) => [entries[2], entries[0]]);
    const { input, dd } = setup([history, suggest, failing], { arrange });
    await typeAndShow(input, " he ");

    expect(arrange).toHaveBeenCalledWith([
      { provider: history, candidate: { type: "history", text: "h1", summary: "" } },
      { provider: suggest, candidate: { type: "suggest", text: "s1", summary: "" } },
      { provider: suggest, candidate: { type: "suggest", text: "s2", summary: "" } },
    ], "he");
    expect(texts(dd)).toEqual(["s2", "h1"]);
    expect(items(dd).map((li) => li.id)).toEqual(["q-suggest-0", "q-history-1"]);
    pressKey(input, "ArrowDown");
    pressKey(input, "Enter");
    expect(suggest.choose).toHaveBeenCalledTimes(1);
    expect(history.choose).not.toHaveBeenCalled();
  });

  it("closes the list when it leaves nothing", async () => {
    let limit = 1;
    const { input, dd } = setup([textProvider(["s1"])], { arrange: (entries) => entries.slice(0, limit) });
    await typeAndShow(input);
    limit = 0;
    await typeAndShow(input, "hel");
    expectClosed(input, dd);
  });
});

// --- slow providers --------------------------------------------------------------------------------

describe("options.timeoutMs", () => {
  const TIMEOUT_MS = 1000;

  function setupHeld(options = { timeoutMs: TIMEOUT_MS }) {
    const history = fakeProvider("history", []);
    const suggest = fakeProvider("suggest", []);
    const historyRequests = holdResponses(history);
    const suggestRequests = holdResponses(suggest);
    return { ...setup([history, suggest], options), historyRequests, suggestRequests };
  }

  it("shows what arrived once a provider takes too long, aborts it and ignores its late answer", async () => {
    const { input, dd, historyRequests, suggestRequests } = setupHeld();
    await typeAndShow(input);
    suggestRequests[0].resolve(["s1"]);
    await vi.advanceTimersByTimeAsync(TIMEOUT_MS - 1);
    expect(isShown(dd)).toBe(false);
    expect(historyRequests[0].signal.aborted).toBe(false);
    await vi.advanceTimersByTimeAsync(1);
    expect(texts(dd)).toEqual(["s1"]);
    expect(historyRequests[0].signal.aborted).toBe(true);

    historyRequests[0].resolve(["late"]);
    await flush();
    expect(texts(dd)).toEqual(["s1"]);
  });

  it.each([
    ["keeps the list of the same text", "he", ["h1", "s1"]],
    ["closes the list of another text", "hel", []],
  ])("%s when every provider takes too long", async (_name, nextText, shownTexts) => {
    const { input, dd, historyRequests, suggestRequests } = setupHeld();
    await typeAndShow(input);
    historyRequests[0].resolve(["h1"]);
    suggestRequests[0].resolve(["s1"]);
    await flush();
    await typeAndShow(input, nextText);
    await vi.advanceTimersByTimeAsync(TIMEOUT_MS);
    expect(texts(dd)).toEqual(shownTexts);
    expect(isShown(dd)).toBe(shownTexts.length > 0);
  });

  it("waits for a provider that is asked alone", async () => {
    const provider = textProvider([]);
    const requests = holdResponses(provider);
    const { input, dd } = setup([emptyBoxProvider([]), provider], { timeoutMs: TIMEOUT_MS });
    await typeAndShow(input);
    await vi.advanceTimersByTimeAsync(TIMEOUT_MS * 10);
    expect(requests[0].signal.aborted).toBe(false);
    requests[0].resolve(["s1"]);
    await flush();
    expect(texts(dd)).toEqual(["s1"]);
  });

  it("waits for every provider without the option", async () => {
    const { input, dd, historyRequests, suggestRequests } = setupHeld({});
    await typeAndShow(input);
    suggestRequests[0].resolve(["s1"]);
    await vi.advanceTimersByTimeAsync(TIMEOUT_MS * 10);
    expect(isShown(dd)).toBe(false);
    historyRequests[0].resolve(["h1"]);
    await flush();
    expect(texts(dd)).toEqual(["h1", "s1"]);
  });

  it("leaves no timer once the providers have answered", async () => {
    const { input, historyRequests, suggestRequests } = setupHeld();
    await typeAndShow(input);
    const numTimersWhileWaiting = vi.getTimerCount();
    historyRequests[0].resolve(["h1"]);
    suggestRequests[0].resolve(["s1"]);
    await flush();
    expect(vi.getTimerCount()).toBe(numTimersWhileWaiting - 1);
  });
});

// --- switching between the empty box and text ------------------------------------------------------

describe("a provider for both the empty box and text", () => {
  it("has its list of the empty box closed once there is text", async () => {
    const provider = fakeProvider("history", ["h1"]);
    const { input, dd } = setup([provider]);
    click(input);
    await flush();
    typeText(input, "h");
    expectClosed(input, dd);
  });

  it("has its list of a text closed once the box is emptied", async () => {
    const provider = fakeProvider("history", ["h1"]);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    typeText(input, "");
    expectClosed(input, dd);
  });
});

// --- responses that are no longer wanted ----------------------------------------------------------

const CANCELLERS = {
  typing: ({ input }) => typeText(input, "hex"),
  Escape: ({ input }) => pressKey(input, "Escape"),
  blur: ({ input }) => input.blur(),
  "close()": ({ controller }) => controller.close(),
  "destroy()": ({ controller }) => controller.destroy(),
};

describe.each(Object.entries(CANCELLERS))("after %s", (name, cancel) => {
  it("a scheduled request is not made", async () => {
    const provider = textProvider(["s1"]);
    const box = setup([provider]);
    typeText(box.input, "he");
    cancel(box);
    await vi.advanceTimersByTimeAsync(1000);
    // typing schedules a request of its own
    expect(queriesOf(provider)).toEqual(name === "typing" ? ["hex"] : []);
  });

  it("the signal of a request in flight is aborted", async () => {
    const provider = textProvider([]);
    const requests = holdResponses(provider);
    const box = setup([provider]);
    await typeAndShow(box.input);
    expect(requests[0].signal.aborted).toBe(false);
    cancel(box);
    expect(requests[0].signal.aborted).toBe(true);
  });

  it("the response of a request in flight does not open the list", async () => {
    const provider = textProvider([]);
    const requests = holdResponses(provider);
    const box = setup([provider]);
    await typeAndShow(box.input);
    cancel(box);
    requests[0].resolve(["late"]);
    await flush();
    expect(isShown(box.dd)).toBe(false);
    expect(box.dd.children.length).toBe(0);
  });
});

describe.each(Object.entries(CANCELLERS).filter(([name]) => name !== "destroy()"))("after %s", (_name, cancel) => {
  it("an arrow key can request again without waiting for the old response", () => {
    const provider = textProvider([]);
    const requests = holdResponses(provider);
    const box = setup([provider]);
    box.input.value = "he";
    pressKey(box.input, "ArrowDown");
    cancel(box);
    box.input.focus();
    box.input.value = "he";
    pressKey(box.input, "ArrowDown");
    expect(requests).toHaveLength(2);
  });
});

describe("a response", () => {
  it("is dropped when the box changed without an input event", async () => {
    const provider = textProvider([]);
    const requests = holdResponses(provider);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    input.value = "other";
    requests[0].resolve(["late"]);
    await flush();
    expectClosed(input, dd);
  });

  it("is dropped when the input left the document", async () => {
    const provider = textProvider([]);
    const requests = holdResponses(provider);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    input.remove();
    requests[0].resolve(["late"]);
    await flush();
    expect(dd.children.length).toBe(0);
  });

  it("that arrives while the arrows walk the older list puts the typed text back and replaces it", async () => {
    const provider = textProvider(["old1", "old2"]);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    const requests = holdResponses(provider);
    await typeAndShow(input, "hel");
    pressKey(input, "ArrowDown");
    expect(input.value).toBe("old1");

    requests[0].resolve(["new"]);
    await flush();
    expect(input.value).toBe("hel");
    expect(texts(dd)).toEqual(["new"]);
    expect(activeFlags(dd)).toEqual([false]);
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
  });
});

describe("a response to a click on a box that is not in use", () => {
  it.each([
    ["does not have the focus", (other) => other.focus()],
    ["is on a page that lost the focus", () => vi.spyOn(document, "hasFocus").mockReturnValue(false)],
  ])("is dropped when the box %s, also without a blur of the box", async (_name, leave) => {
    const provider = emptyBoxProvider(["h1"]);
    const { input, dd } = setup([provider]);
    const other = document.createElement("button");
    document.body.append(other);
    other.focus();
    leave(other);
    // a click from a script: the box never had the focus, so no blur cancels the request
    click(input);
    await flush();
    expect(provider.fetch).toHaveBeenCalledTimes(1);
    expectClosed(input, dd);
    vi.restoreAllMocks();
  });
});

// --- keys, mouse, focus ----------------------------------------------------------------------------

describe("keys", () => {
  it("Escape restores the typed text, closes the list and keeps the browser from clearing the box", async () => {
    const { input, dd } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    expect(pressKey(input, "Escape").defaultPrevented).toBe(true);
    expect(input.value).toBe("he");
    expectClosed(input, dd);
    expect(pressKey(input, "Escape").defaultPrevented).toBe(false);
  });

  it("Enter without a selection closes the list and is left to the form; Tab is left alone", async () => {
    const provider = textProvider(["s1"]);
    const { input, dd } = setup([provider]);
    await typeAndShow(input);
    expect(pressKey(input, "Tab").defaultPrevented).toBe(false);
    expect(isShown(dd)).toBe(true);
    expect(pressKey(input, "Enter").defaultPrevented).toBe(false);
    expectClosed(input, dd);
    expect(pressKey(input, "Enter").defaultPrevented).toBe(false);
    expect(provider.choose).not.toHaveBeenCalled();
  });

  it.each([
    { isComposing: true },
    { keyCode: 229 },
    { ctrlKey: true },
    { metaKey: true },
    { shiftKey: true },
  ])("ignores a key with %o", async (init) => {
    const { input, dd } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    expect(pressKey(input, "ArrowDown", init).defaultPrevented).toBe(false);
    expect(activeFlags(dd)).toEqual([false]);
  });

  it("ignores a key that someone else handled", async () => {
    const { input, dd } = mountBox();
    input.addEventListener("keydown", (ev) => ev.preventDefault());
    attachCandidates(input, dd, [textProvider(["s1"])]);
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    expect(activeFlags(dd)).toEqual([false]);
  });

  it("isImeKey tells a composition key", () => {
    expect(isImeKey(new KeyboardEvent("keydown", { isComposing: true }))).toBe(true);
    expect(isImeKey(new KeyboardEvent("keydown", { keyCode: 229 }))).toBe(true);
    expect(isImeKey(new KeyboardEvent("keydown", { key: "Enter" }))).toBe(false);
  });
});

describe("mouse", () => {
  it("selects on a move without writing into the box, and drops that selection on leave", async () => {
    const { input, dd } = setup([textProvider(["s1", "s2"])]);
    await typeAndShow(input);
    mouse(items(dd)[1].querySelector(".candidate-text"), "mousemove");
    expect(activeFlags(dd)).toEqual([false, true]);
    expect(input.getAttribute("aria-activedescendant")).toBe("q-suggest-1");
    expect(input.value).toBe("he");
    mouse(dd, "mousemove"); // not over a candidate
    expect(activeFlags(dd)).toEqual([false, true]);
    mouse(dd, "mouseleave");
    expect(activeFlags(dd)).toEqual([false, false]);
    expect(input.hasAttribute("aria-activedescendant")).toBe(false);
  });

  it("keeps a selection the keys made when the pointer leaves", async () => {
    const { input, dd } = setup([textProvider(["s1", "s2"])]);
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    mouse(dd, "mouseleave");
    expect(activeFlags(dd)).toEqual([true, false]);
  });
});

describe("focus", () => {
  it("drops the selection at once on blur and closes the list 150 ms later", async () => {
    const { input, dd } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    input.blur();
    expect(activeFlags(dd)).toEqual([false]);
    await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS - 1);
    expect(isShown(dd)).toBe(true);
    await vi.advanceTimersByTimeAsync(1);
    expectClosed(input, dd);
    expect(input.value).toBe("s1");
  });

  it("keeps the list when the box is focused again in time", async () => {
    const { input, dd } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    input.blur();
    input.focus();
    await vi.advanceTimersByTimeAsync(1000);
    expect(isShown(dd)).toBe(true);
  });

  it("times the close from the last blur, not from an earlier one", async () => {
    const { input, dd } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    input.blur();
    await vi.advanceTimersByTimeAsync(100);
    input.focus();
    input.blur();
    await vi.advanceTimersByTimeAsync(100);
    expect(isShown(dd)).toBe(true);
    await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS - 100);
    expectClosed(input, dd);
  });

  it("counts a page that lost the focus as left", async () => {
    const { input, dd } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    vi.spyOn(document, "hasFocus").mockReturnValue(false);
    input.dispatchEvent(new Event("blur"));
    await vi.advanceTimersByTimeAsync(BLUR_CLOSE_MS);
    expectClosed(input, dd);
    vi.restoreAllMocks();
  });
});

describe("revert()", () => {
  it("puts the typed text back over a candidate the arrows wrote, and closes the list", async () => {
    const { input, dd, controller } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    expect(input.value).toBe("s1");
    controller.revert();
    expect(input.value).toBe("he");
    expectClosed(input, dd);
  });

  it("keeps the text of the box when the arrows have not written into it", async () => {
    const { input, dd, controller } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    controller.revert();
    expect(input.value).toBe("he");
    expectClosed(input, dd);
  });

  it("leaves the box alone after destroy()", async () => {
    const { input, controller } = setup([textProvider(["s1"])]);
    await typeAndShow(input);
    pressKey(input, "ArrowDown");
    controller.destroy();
    input.value = "newer";
    controller.revert();
    expect(input.value).toBe("newer");
  });
});

describe("destroy()", () => {
  it("clears the timers, removes the listeners and leaves the box to a newer controller", async () => {
    const provider = fakeProvider("suggest", ["s1"]);
    const { input, dd, controller } = setup([provider]);
    const setTimer = vi.spyOn(globalThis, "setTimeout");
    const clearTimer = vi.spyOn(globalThis, "clearTimeout");
    typeText(input, "he");
    input.blur();
    controller.destroy();
    // jsdom sets timers of its own: only the controller's debounce and blur delays are of interest
    const timerIds = setTimer.mock.results
      .filter((_result, i) => [DEBOUNCE_MS, BLUR_CLOSE_MS].includes(setTimer.mock.calls[i][1]))
      .map((result) => result.value);
    const clearedIds = clearTimer.mock.calls.map(([id]) => id);
    expect(timerIds).toHaveLength(2);
    expect(clearedIds).toEqual(expect.arrayContaining(timerIds));
    vi.restoreAllMocks();

    input.focus();
    await typeAndShow(input, "hel");
    click(input);
    pressKey(input, "ArrowDown");
    expect(provider.fetch).not.toHaveBeenCalled();

    attachCandidates(input, dd, [textProvider(["newer"])]);
    await typeAndShow(input, "hell");
    controller.close();
    expect(texts(dd)).toEqual(["newer"]);
  });
});
