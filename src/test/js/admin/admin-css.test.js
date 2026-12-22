// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

// The console's stylesheet is plain CSS, so the check reads the shipped file as text. fileURLToPath is given the URL as a STRING:
// the suite runs under jsdom, whose global URL is not node's. src/test/js/admin/ -> repo root is four levels up.
const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), "../../../..");
const css = readFileSync(join(repoRoot, "src/main/webapp/css/admin/admin.css"), "utf8");

describe("admin.css target size", () => {
  it("keeps a link that is the content of a table cell at least 24 x 24 CSS px", () => {
    // the words of the search log tables were 17 px high on a phone (WCAG 2.5.8); a link that is a button keeps the size of its .btn
    const rule = css.match(/\.table td > a:not\(\.btn\) \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/min-height: 24px/);
    expect(rule[1]).toMatch(/min-width: 24px/);
    expect(rule[1]).toMatch(/display: inline-flex/);
  });

  it("keeps a link in the title of a card (the path of the storage screen) at least 24 x 24 CSS px", () => {
    // the bucket and the folder links of /admin/storage/ were 24 x 19 and 20 x 19 px
    const rule = css.match(/\.card-title a \{([^}]*)\}/);
    expect(rule).not.toBeNull();
    expect(rule[1]).toMatch(/min-height: 24px/);
    expect(rule[1]).toMatch(/min-width: 24px/);
    expect(rule[1]).toMatch(/display: inline-flex/);
    expect(rule[1]).toMatch(/align-items: center/);
  });
});
