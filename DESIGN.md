# Fess design system

What the Fess logo, colours and parts are, and when to use which. It is the
reference for everything that carries the Fess name: the bundled `bootstrap`
theme, the other themes, and fess.codelibs.org. A new theme, page or tool should
start from the same values.

This file says what a colour is for. Each product defines the values in its own
stylesheet, so change them there and here together. In this repository that is
the palette at the top of `src/main/webapp/themes/bootstrap/assets/styles.css`.

## Principles

1. **Navy carries the page.** Filled areas and primary buttons are navy.
2. **Orange points, it does not decorate.** It is for the band of the logo, the
   call to action on a navy ground, and the mark of where you are. If everything
   is orange, nothing is.
3. **Text reads at 4.5:1 or better** (WCAG 2.1 AA) on the surface it lands on,
   in light and dark mode.
4. **Colour is never the only signal.** Links in running text are underlined;
   callouts have an icon and a title.

## Logo

There are two logos, and a place uses one or the other, never both side by side.
The name is written "Fess", not "FESS" or "fess".

| Where | Logo |
|---|---|
| Square, no room for letters: favicon, app icon, social icon | the mark |
| Room on both sides: home page, login, admin sidebar, social card | the wordmark, wide spacing (4.3 times as wide as high) |
| In a row with other parts: search header, site header and footer | the wordmark, narrow spacing (2.4 times as wide as high) |

- The letters are navy `#144459` and the band is orange `#f26b3a`. On a dark
  ground the letters are white and the band stays orange.
- Only the letter spacing differs between the two wordmarks. Do not redraw,
  stretch or recolour single letters.
- Keep the file names. Installed themes and published pages refer to them.

| File in `src/main/webapp/` | Logo |
|---|---|
| `favicon.ico`, `images/favicon.svg`, `themes/bootstrap/assets/favicon.svg` | the mark |
| `themes/bootstrap/assets/logo.png` | wide, for a light ground; in dark mode the theme turns all of it white, band included |
| `themes/bootstrap/assets/logo-head.png`, `logo-head-dark.png` | narrow, for a light and a dark ground |
| `images/logo-top.png`, `images/logo-head.png` | wide: `logo-top.png` for the login page, `logo-head.png` for the admin sidebar and the login page on the dark theme |

## Colour scales

| Navy | | Orange | |
|---|---|---|---|
| 50 | `#eef4f6` | 50 | `#fff3ee` |
| 100 | `#d9e5ea` | 300 | `#ff9f7c` |
| 200 | `#b3cad4` | 400 | `#f98357` |
| 300 | `#82a7b6` | **500** | **`#f26b3a`** |
| 500 | `#2b6379` | 700 | `#b23f14` |
| 600 | `#1c5168` | | |
| **700** | **`#144459`** | | |
| 800 | `#0f3445` | | |
| 900 | `#0b2531` | | |
| 950 | `#071820` | | |

## Roles

The number is the contrast against the ground of that mode: white in light,
`#0b1a22` in dark, or the button's own fill.

| Role | Light | | Dark | |
|---|---|---|---|---|
| Page ground | `#ffffff` | | `#0b1a22` | |
| Raised or tinted surface | `#eef4f6` | | `#13252f` | |
| Code block | `#071820` | | `#071820` | |
| Border | `#d9e2e7` | | `#2a3f4a` | |
| Heading | `#14232b` | 16.1 | `#ffffff` | 17.7 |
| Body text | `#4c5b64` | 7.0 | `#a9bac2` | 8.9 |
| Muted text | `#5c6b74` | 5.5 | `#8ea3ad` | 6.7 |
| Link | `#12678a` | 6.3 | `#7cc4de` | 9.1 |
| Inline code | `#a3124f` | 7.6 | `#ffb3d1` | 10.6 |
| Primary button | white on `#144459` | 10.5 | white on `#2b6379` | 6.6 |
| Call to action | `#071820` on `#f26b3a` | 6.0 | the same | 6.0 |
| Information | `#12678a` | 6.3 | `#7cc4de` | 9.1 |
| Success | `#1f7a4d` | 5.3 | `#7ed3a4` | 9.9 |
| Warning | `#8a5a00` | 5.9 | `#e6c25a` | 10.3 |
| Danger | `#c0262d` | 5.9 | `#ff9a9a` | 8.7 |

Warnings are ochre so that they are not mistaken for the orange of the brand.

Some products depart from the table:

- **The `bootstrap` theme** sets headings and running text in one colour,
  `#14232b` (`#dbe5ea` in dark), and uses "Body text" for secondary text such as
  the snippet of a result. Code sits on a tint of the page, not on the dark
  block. Success, warning, danger, information and inline code keep the colours
  of Bootstrap or one close to them. A visited result is `#5b4a78`, or `#b9a6dc`
  in dark.
- **fess.codelibs.org** has a slightly blue page, `#f6f9fc`, with white cards on
  it. Its border in dark is white at 13%.
- **The admin console** has the logo and favicon only; its colours are those of
  AdminLTE.

## Parts

- **Primary button** — navy with white text. The normal button on a white or
  pale ground.
- **Call to action** — orange with dark text, on a navy or dark ground only, one
  per section. Never white text on orange (3.0:1).
- **Outline button** — for the second choice beside either of the above.
- **Header** — the ground of the page, not a filled bar.
- **Where you are** — an orange bar at the left edge: 3px on the current page in
  a sidebar, 2px on the current heading in a page outline.
- **Callouts** — a 4px bar and an icon in the role's colour, on a light tint of
  it.

Fonts, spacing and corner radii are not fixed here; keep those of the framework
in use.

## Do not

- set text in orange on white; `#b23f14` (5.8:1) is the orange for text, if one
  is needed
- spell a brand or role colour out in a rule; name a variable of the palette, and
  add one if none fits
- edit the files of a framework; override its variables instead
