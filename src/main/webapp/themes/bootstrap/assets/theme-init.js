/* Runs before the page is drawn: sets the colour scheme, and hides the page until app.js has
   set it up (the second block below).

   Colour scheme of the theme: follows the operating system's light or dark setting.
   A classic script (no module, no defer) so it runs in <head> before the stylesheets and
   a dark visitor gets no light flash. The CSP forbids an inline script, hence the file.
   An explicit choice wins over the system: data-theme="light" or data-theme="dark" on <html>
   (the attribute the admin console uses too). Without it the system decides, and index.html's
   data-bs-theme="light" is what a browser without matchMedia or JavaScript keeps. */
(function () {
  var root = document.documentElement;
  var query = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;
  function apply() {
    var forced = root.getAttribute("data-theme");
    var scheme = forced === "light" || forced === "dark" ? forced : (query && query.matches ? "dark" : "light");
    root.setAttribute("data-bs-theme", scheme);
  }
  apply();
  if (query && query.addEventListener) {
    query.addEventListener("change", apply);
  }
})();

/* Keeps the page out of sight until app.js has set it up. index.html has the layout of the
   results view in English, which would otherwise show for a moment on every page before the
   config, the messages and the route are applied. styles.css hides the contents while
   data-fess-loading is on <html>; main() in app.js removes it. The timer only makes the page
   visible again when app.js does not get that far (it failed to load, or a request hangs). */
(function () {
  const MAX_INITIAL_HIDE_MS = 5000;
  const root = document.documentElement;
  root.setAttribute("data-fess-loading", "");
  window.setTimeout(function () {
    root.removeAttribute("data-fess-loading");
  }, MAX_INITIAL_HIDE_MS);
})();
