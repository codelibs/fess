// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

// The theme's stylesheet is plain CSS, so the check reads the shipped file as text. fileURLToPath is given the URL as a
// STRING: the suite runs under jsdom, whose global URL is not node's. src/test/js/themes/bootstrap/ -> repo root is five levels up.
const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), "../../../../..");
const css = readFileSync(join(repoRoot, "src/main/webapp/themes/bootstrap/assets/styles.css"), "utf8");
const reducedMotion = [...css.matchAll(/@media \(prefers-reduced-motion: reduce\) \{([\s\S]*?)\n\}/g)].map(m => m[1]).join("\n");

describe("styles.css under prefers-reduced-motion: reduce", () => {
  it("stops the slide-in of the search options drawer", () => {
    // the drawer animates `right` with `transition: all .4s`; a visitor who asked for less motion gets it at once
    expect(css).toMatch(/#searchOptions \.container \{[^}]*transition: all \.4s/);
    expect(reducedMotion).toMatch(/#searchOptions \.container \{ transition: none; \}/);
  });

  it("keeps the existing result card exemption", () => {
    expect(reducedMotion).toMatch(/\.result-card \{ transition: none; \}/);
  });
});

describe("styles.css suggest lists", () => {
  it("wraps a long candidate that has no space, in the home and advanced search lists", () => {
    expect(css).toMatch(/\n\.suggest-dropdown \.list-group-item \{ overflow-wrap: anywhere; \}/);
  });

  it("cuts a long candidate that has no space with an ellipsis in the header list, instead of letting it out of its row", () => {
    // the query is a box no wider than the row, and the row cuts what its conditions overflow
    for (const selector of ["\\.candidate-text", "\\.list-group-item"]) {
      const rule = css.match(new RegExp(`\\n#suggest-dropdown ${selector} \\{([^}]*)\\}`));
      expect(rule, selector).not.toBeNull();
      expect(rule[1]).toMatch(/overflow: hidden/);
      expect(rule[1]).toMatch(/text-overflow: ellipsis/);
    }
    const text = css.match(/\n#suggest-dropdown \.candidate-text \{([^}]*)\}/);
    expect(text[1]).toMatch(/display: inline-block/);
    expect(text[1]).toMatch(/max-width: 100%/);
  });
});

describe("styles.css result snippet", () => {
  it("gives the snippet DESIGN.md's body text, under the headings and the running text", () => {
    const rule = css.match(/\n#result \.body \.description \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/color: var\(--bs-secondary-color\)/);
  });
});

describe("styles.css skip link", () => {
  it("raises the skip link of index.html above the fixed header, on the page's ground", () => {
    const html = readFileSync(join(repoRoot, "src/main/webapp/themes/bootstrap/index.html"), "utf8");
    const link = new DOMParser().parseFromString(html, "text/html").querySelector('a[href="#page-root"]');
    expect(link.classList.contains("skip-link")).toBe(true);
    const bootstrap = readFileSync(join(repoRoot, "src/main/webapp/themes/bootstrap/assets/vendor/bootstrap/bootstrap.min.css"), "utf8");
    const header = Number(bootstrap.match(/\.fixed-top\{[^}]*z-index:(\d+)/)[1]);
    const rule = css.match(/\n\.skip-link \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(Number(rule[1].match(/z-index: (\d+)/)[1])).toBeGreaterThan(header);
    expect(rule[1]).toMatch(/background: var\(--bs-body-bg\)/);
  });
});

describe("styles.css target size", () => {
  it("keeps each link of the options bar at least 24 x 24 CSS px", () => {
    const rule = css.match(/#options-bar \.badge \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/min-height: 24px/);
    expect(rule[1]).toMatch(/min-width: 24px/);
  });

  it("keeps the URL copy button of a result at least 24 x 24 CSS px, with its glyph centred", () => {
    // bare icon button: 20 x 16 px before, which is under the 24 px of WCAG 2.5.8 on a phone
    const rule = css.match(/#result \.url-copy-btn \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/min-height: 24px/);
    expect(rule[1]).toMatch(/min-width: 24px/);
    expect(rule[1]).toMatch(/display: inline-flex/);
    expect(rule[1]).toMatch(/align-items: center/);
    expect(rule[1]).toMatch(/justify-content: center/);
  });

  it("keeps a facet entry, a link that fills its row, at least 24 px high", () => {
    // an inline link is as high as its text: 18 px at 1280 px, where the facets are in the sidebar
    for (const id of ["facet-body", "facet-body-mobile"]) {
      expect(css).toMatch(new RegExp(`#${id} \\.list-group-item > a[,\\s{]`));
    }
    const rule = css.match(/#facet-body \.list-group-item > a, #facet-body-mobile \.list-group-item > a \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/display: block/);
    expect(rule[1]).toMatch(/min-height: 24px/);
  });

  it("keeps each popular word, on the home page, in the results header and in the empty state, at least 24 x 24 CSS px", () => {
    const rule = css.match(/#home-popular-words a, #results-popular-words a, #popular-words a \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/min-height: 24px/);
    expect(rule[1]).toMatch(/min-width: 24px/);
  });
});

describe("styles.css dark colour scheme", () => {
  it("gives the outline secondary buttons a text colour that reads on the dark page", () => {
    // Bootstrap's own --bs-btn-color of .btn-outline-secondary is #6c757d in both schemes: 3.29:1 on #212529
    const rule = css.match(/\[data-bs-theme="dark"\] \.btn-outline-secondary \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/--bs-btn-color: var\(--bs-secondary-color\)/);
  });

  it("gives the outline danger buttons and the danger text the danger text colour of the dark scheme", () => {
    // Bootstrap's #dc3545 is 3.41:1 on #212529 (Delete of a passkey or a tag, the inline errors)
    expect(css).toMatch(/\[data-bs-theme="dark"\] \.btn-outline-danger \{ --bs-btn-color: var\(--bs-danger-text-emphasis\); \}/);
    expect(css).toMatch(/\[data-bs-theme="dark"\] \.text-danger \{ color: var\(--bs-danger-text-emphasis\) !important; \}/);
  });
});

// WCAG 2.x contrast ratio of two #rrggbb colours
const luminance = hex => {
  const [r, g, b] = [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map(c => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};
const contrast = (a, b) => {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
};

describe("styles.css palette", () => {
  // the block of a scheme that sets Bootstrap's variables, as { name: "#rrggbb" }
  const palette = scheme => {
    const block = css.match(new RegExp(`\\n\\[data-bs-theme="${scheme}"\\] \\{(\\s[^}]*--fess-fill:[^}]*)\\}`));
    expect(block, scheme).not.toBeNull();
    return Object.fromEntries([...block[1].matchAll(/(--[a-z-]+): (#[0-9a-f]{6});/g)].map(m => [m[1], m[2]]));
  };

  it.each([["light", "#ffffff"], ["dark", null]])("reads at 4.5:1 or more in the %s scheme", (scheme, page) => {
    const p = palette(scheme);
    const grounds = [page ?? p["--bs-body-bg"], p["--bs-tertiary-bg"]];
    for (const text of ["--bs-body-color", "--bs-secondary-color", "--bs-tertiary-color", "--bs-link-color", "--fess-visited"]) {
      grounds.forEach(ground => expect(contrast(p[text], ground), `${text} on ${ground}`).toBeGreaterThanOrEqual(4.5));
    }
    expect(contrast(p["--bs-primary-text-emphasis"], p["--bs-primary-bg-subtle"])).toBeGreaterThanOrEqual(4.5);
    // white text on the filled buttons and badges
    expect(contrast("#ffffff", p["--fess-fill"])).toBeGreaterThanOrEqual(4.5);
    expect(contrast("#ffffff", p["--fess-fill-hover"])).toBeGreaterThanOrEqual(4.5);
  });

  it.each([["light", "#ffffff"], ["dark", null]])("draws the focus of a field and of a header link at 3:1 or more in the %s scheme", (scheme, page) => {
    const p = palette(scheme);
    const ground = page ?? p["--bs-body-bg"];
    expect(contrast(p["--fess-focus-border"], ground)).toBeGreaterThanOrEqual(3);
    const rule = css.match(/\n\.nav-link:focus-visible \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/outline: 2px solid var\(--bs-primary\)/);
    expect(rule[1]).toMatch(/box-shadow: none/);
    expect(contrast(p["--bs-primary"], ground)).toBeGreaterThanOrEqual(3);
  });

  it.each(["light", "dark"])("tells the user's chat bubble from the answer's in the %s scheme", scheme => {
    const p = palette(scheme);
    expect(p["--fess-user-bubble"]).not.toBe(p["--bs-tertiary-bg"]);
    expect(contrast(p["--bs-body-color"], p["--fess-user-bubble"])).toBeGreaterThanOrEqual(4.5);
    const rules = [...css.matchAll(/\.chat-msg\.user \{([^}]*)\}/g)];
    expect(rules.length).toBeGreaterThan(0);
    rules.forEach(rule => expect(rule[1]).toMatch(/background: var\(--fess-user-bubble\)/));
  });

  it("leaves the border of the focused header search box to the focus colour", () => {
    // an ID selector would otherwise beat `.form-control:focus`
    expect(css).toMatch(/\n#query:not\(:focus\) \{ border-color: /);
    expect(css).not.toMatch(/\n#query \{[^}]*border-color/);
  });

  it("shows the header logo with white letters in the dark scheme, from a file the theme has", () => {
    const rule = css.match(/\[data-bs-theme="dark"\] \.navbar-brand img \{ content: url\("([^"]+)"\); \}/);
    expect(rule).not.toBeNull();
    expect(existsSync(join(repoRoot, "src/main/webapp/themes/bootstrap/assets", rule[1]))).toBe(true);
  });
});

describe("styles.css focused switch", () => {
  it("draws the knob in the colour of the focused border, in both schemes", () => {
    const knob = prefix => css.match(new RegExp(`\\n${prefix}\\.form-switch \\.form-check-input:focus:not\\(:checked\\) \\{[^\\n]*fill='%23([0-9a-f]{6})'`))?.[1];
    const border = [...css.matchAll(/--fess-focus-border: #([0-9a-f]{6});/g)].map(m => m[1]);
    expect(border).toHaveLength(2);
    expect([knob(""), knob('\\[data-bs-theme="dark"\\] ')]).toEqual(border);
  });
});

describe("styles.css code colour", () => {
  it("reads at 4.5:1 or more in the light scheme, on the help page's code and in a chat answer", () => {
    // Bootstrap's --bs-code-color #d63384 is 4.27:1 on the #f8f9fa of `.help-section code` (the search syntax examples)
    const rule = css.match(/\n\[data-bs-theme="light"\] \{ --bs-code-color: (#[0-9a-f]{6}); \}/);
    expect(rule).not.toBeNull();
    const help = css.match(/\.help-section code \{ background: (#[0-9a-f]{6});/);
    expect(help).not.toBeNull();
    expect(contrast(rule[1], help[1])).toBeGreaterThanOrEqual(4.5);
    // the code of a chat answer lies on the assistant's bubble, --bs-tertiary-bg
    const bubble = css.match(/\n\[data-bs-theme="light"\] \{[^}]*--bs-tertiary-bg: (#[0-9a-f]{6});/);
    expect(bubble).not.toBeNull();
    expect(contrast(rule[1], bubble[1])).toBeGreaterThanOrEqual(4.5);
  });

  it("leaves the dark scheme to Bootstrap's own code colour", () => {
    // :root also matches <html data-bs-theme="dark">, so a rule on :root would override the dark value
    const rules = [...css.replace(/\/\*[\s\S]*?\*\//g, "").matchAll(/([^{}]+)\{[^{}]*--bs-code-color[^{}]*\}/g)].map(m => m[1].trim());
    expect(rules).toEqual(['[data-bs-theme="light"]']);
  });
});

describe("styles.css while app.js sets the page up", () => {
  const html = readFileSync(join(repoRoot, "src/main/webapp/themes/bootstrap/index.html"), "utf8");
  // Applied to the shipped index.html, so a rule that no longer matches its markup fails here.
  const hidden = ["#brand-link", "#query", "#header-nav", "#headerNavToggle", "#page-root", "footer"];

  it("hides everything but the navbar of index.html, and shows it once the mark is gone", () => {
    document.body.innerHTML = new DOMParser().parseFromString(html, "text/html").body.innerHTML;
    const style = document.createElement("style");
    style.textContent = css;
    document.head.appendChild(style);
    const visibility = selector => getComputedStyle(document.querySelector(selector)).visibility;
    try {
      document.documentElement.setAttribute("data-fess-loading", "");
      expect(visibility("header .navbar")).toBe("visible");
      hidden.forEach(selector => expect(visibility(selector), selector).toBe("hidden"));
      document.documentElement.removeAttribute("data-fess-loading");
      hidden.forEach(selector => expect(visibility(selector), selector).toBe("visible"));
    } finally {
      document.documentElement.removeAttribute("data-fess-loading");
      style.remove();
      document.body.innerHTML = "";
    }
  });
});
