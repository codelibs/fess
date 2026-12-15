// Google Analytics 4 / Google Tag Manager for the theme pages. Fess adds this script to a theme's
// entry file when an ID is set in Admin > General, with the IDs in data-ga4-id and data-gtm-id.
// Themes need no code of their own: it listens for the fess:search:after event of the theme and for
// clicks on the go/ result links. Page views are left to the Google tag.
(function () {
  "use strict";

  var script = document.currentScript;
  var ga4Id = script.getAttribute("data-ga4-id");
  var gtmId = script.getAttribute("data-gtm-id");
  var searchTerm = "";

  window.dataLayer = window.dataLayer || [];

  function gtag() {
    window.dataLayer.push(arguments);
  }

  function load(src) {
    var element = document.createElement("script");
    element.async = true;
    element.src = src;
    document.head.appendChild(element);
  }

  if (gtmId) {
    window.dataLayer.push({ "gtm.start": Date.now(), event: "gtm.js" });
    load("https://www.googletagmanager.com/gtm.js?id=" + encodeURIComponent(gtmId));
  }
  if (ga4Id) {
    gtag("js", new Date());
    gtag("config", ga4Id);
    load("https://www.googletagmanager.com/gtag/js?id=" + encodeURIComponent(ga4Id));
  }

  // GTM triggers on the object pushed to dataLayer, the Google tag on the gtag() call.
  function send(name, params) {
    if (gtmId) {
      window.dataLayer.push(Object.assign({ event: name }, params));
    }
    if (ga4Id) {
      gtag("event", name, Object.assign({ send_to: ga4Id }, params));
    }
  }

  document.addEventListener("fess:search:after", function (event) {
    var response = event.detail || {};
    searchTerm = response.q || "";
    if (!searchTerm) {
      return;
    }
    send("search", {
      search_term: searchTerm,
      results_count: Number(response.record_count) || 0,
      page_number: Number(response.page_number) || 1
    });
  });

  function onClick(event) {
    if (event.type === "auxclick" && event.button !== 1) {
      return;
    }
    var link = event.target instanceof Element ? event.target.closest("a[href]") : null;
    if (!link) {
      return;
    }
    var url = new URL(link.href, document.baseURI);
    if (url.origin !== location.origin || url.pathname !== new URL("go/", document.baseURI).pathname) {
      return;
    }
    send("select_content", {
      content_type: "search_result",
      content_id: url.searchParams.get("docId") || "",
      position: (Number(url.searchParams.get("order")) || 0) + 1,
      search_term: searchTerm
    });
  }

  // Capture phase: a theme that stops the event still has its result counted.
  document.addEventListener("click", onClick, true);
  document.addEventListener("auxclick", onClick, true);
})();
