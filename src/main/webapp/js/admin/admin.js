/*
 * Fess admin console behaviour. Plain JavaScript, no libraries.
 *
 * The page markup keeps the attribute hooks the admin screens have always used:
 * data-toggle="modal|collapse|tab", data-target, data-dismiss="modal" and
 * data-widget="pushmenu|treeview", and data-toggle="secret|copy-secret" for a masked value.
 * Event handlers are delegated from the document, so they
 * are registered once; init() prepares the elements that exist when the page loads.
 */
(function() {
  "use strict";

  var NARROW = "(max-width: 991.98px)";
  var FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';
  var NO_ENTER_SUBMIT = "button, [type=submit], [type=reset], [type=button], [type=image], [type=file]";

  function byHash(trigger) {
    var ref = trigger.getAttribute("data-target") || trigger.getAttribute("href") || "";
    return ref.charAt(0) === "#" && ref.length > 1 ? document.getElementById(ref.slice(1)) : null;
  }

  // ---- modal --------------------------------------------------------------------------------
  var openModal = null;
  var modalTrigger = null;
  var backdrop = null;

  // The delete confirmation of a search result reads the document from the button that opened it.
  function fillDeleteConfirmation(modal, trigger) {
    var title = modal.querySelector(".modal-body #delete-doc-title");
    var url = modal.querySelector(".modal-body #delete-doc-url");
    var docId = modal.querySelector(".modal-footer input#docId");
    if (title) {
      title.textContent = trigger.getAttribute("data-title") || "";
    }
    if (url) {
      url.textContent = trigger.getAttribute("data-url") || "";
    }
    if (docId) {
      docId.value = trigger.getAttribute("data-docid") || "";
    }
  }

  function showModal(modal, trigger) {
    if (openModal) {
      hideModal();
    }
    if (modal.id === "confirmToDelete" && trigger) {
      fillDeleteConfirmation(modal, trigger);
    }
    backdrop = document.createElement("div");
    backdrop.className = "modal-backdrop fade show";
    document.body.appendChild(backdrop);
    document.body.classList.add("modal-open");
    modal.classList.add("show");
    modal.removeAttribute("aria-hidden");
    modal.setAttribute("aria-modal", "true");
    openModal = modal;
    modalTrigger = trigger || null;
    var footer = modal.querySelector(".modal-footer");
    var first = modal.querySelector("[autofocus]") || (footer && footer.querySelector(FOCUSABLE)) || modal;
    first.focus();
  }

  function hideModal() {
    if (!openModal) {
      return;
    }
    openModal.classList.remove("show");
    openModal.setAttribute("aria-hidden", "true");
    openModal.removeAttribute("aria-modal");
    document.body.classList.remove("modal-open");
    if (backdrop && backdrop.parentNode) {
      backdrop.parentNode.removeChild(backdrop);
    }
    backdrop = null;
    var back = modalTrigger;
    openModal = null;
    modalTrigger = null;
    if (back && document.contains(back)) {
      back.focus();
    }
  }

  // Tab keeps the focus inside the open dialog.
  function trapFocus(event) {
    var items = Array.prototype.filter.call(openModal.querySelectorAll(FOCUSABLE), function(el) {
      return el.offsetParent !== null;
    });
    if (items.length === 0) {
      event.preventDefault();
      return;
    }
    var first = items[0];
    var last = items[items.length - 1];
    if (event.shiftKey && (document.activeElement === first || document.activeElement === openModal)) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }

  // ---- collapse, tabs, side menu -------------------------------------------------------------
  function toggleCollapse(trigger) {
    var target = byHash(trigger);
    if (!target) {
      return;
    }
    var shown = target.classList.toggle("show");
    trigger.setAttribute("aria-expanded", shown ? "true" : "false");
  }

  function activateTab(trigger) {
    var pane = byHash(trigger);
    if (!pane) {
      return;
    }
    var nav = trigger.closest(".nav");
    if (nav) {
      Array.prototype.forEach.call(nav.querySelectorAll('[data-toggle="tab"]'), function(link) {
        link.classList.remove("active");
        link.setAttribute("aria-selected", "false");
        link.setAttribute("tabindex", "-1");
      });
    }
    trigger.classList.add("active");
    trigger.setAttribute("aria-selected", "true");
    trigger.setAttribute("tabindex", "0");
    if (pane.parentNode) {
      Array.prototype.forEach.call(pane.parentNode.children, function(sibling) {
        sibling.classList.remove("active");
      });
    }
    pane.classList.add("active");
  }

  // Arrow keys, Home and End move between the tabs of one tab list (WAI-ARIA tabs pattern); Space opens the focused tab.
  function moveTab(link, key) {
    var nav = link.closest(".nav");
    var tabs = nav ? Array.prototype.slice.call(nav.querySelectorAll('[data-toggle="tab"]')) : [];
    var at = tabs.indexOf(link);
    if (at < 0) {
      return false;
    }
    var next = key === "Home" ? 0 : key === "End" ? tabs.length - 1
      : key === "ArrowRight" ? (at + 1) % tabs.length : (at - 1 + tabs.length) % tabs.length;
    tabs[next].focus();
    activateTab(tabs[next]);
    return true;
  }

  function togglePushMenu(trigger) {
    var body = document.body;
    var narrow = window.matchMedia(NARROW).matches;
    var open = narrow ? body.classList.toggle("sidebar-open") : !body.classList.toggle("sidebar-collapse");
    trigger.setAttribute("aria-expanded", open ? "true" : "false");
  }

  function toggleTreeview(link) {
    var item = link.parentElement;
    var open = item.classList.toggle("menu-open");
    link.setAttribute("aria-expanded", open ? "true" : "false");
  }

  // ---- secret values: masked until shown, copied without being shown ----------------------------
  // The page writes the value into data-secret of a .secret-value box and a fixed mask into its
  // .secret-text, so neither the value nor its length is on the screen until somebody asks for it.

  function setButtonLabel(button, label, icon) {
    button.setAttribute("aria-label", label);
    button.setAttribute("title", label);
    var glyph = button.querySelector(".fa");
    if (glyph) {
      glyph.className = "fa " + icon;
    }
  }

  function toggleSecret(trigger) {
    var box = trigger.closest(".secret-value");
    var text = box && box.querySelector(".secret-text");
    if (!text) {
      return;
    }
    var show = text.getAttribute("aria-hidden") === "true";
    // the mask the page wrote comes back when the value is hidden again
    if (show && !box.hasAttribute("data-mask")) {
      box.setAttribute("data-mask", text.textContent);
    }
    text.textContent = show ? box.getAttribute("data-secret") || "" : box.getAttribute("data-mask") || "";
    if (show) {
      text.removeAttribute("aria-hidden");
    } else {
      text.setAttribute("aria-hidden", "true");
    }
    setButtonLabel(trigger, trigger.getAttribute(show ? "data-label-hide" : "data-label-show") || "", show ? "fa-eye-slash" : "fa-eye");
  }

  // navigator.clipboard exists only in a secure context, and the admin console is often served over
  // plain HTTP on an intranet: there a hidden text area and the copy command do the work.
  function copyWithCommand(value) {
    var focused = document.activeElement;
    var area = document.createElement("textarea");
    area.value = value;
    area.setAttribute("readonly", "");
    area.style.position = "fixed";
    area.style.top = "0";
    area.style.left = "0";
    area.style.opacity = "0";
    document.body.appendChild(area);
    area.select();
    var copied = false;
    try {
      copied = document.execCommand("copy");
    } catch (e) {
      copied = false;
    }
    document.body.removeChild(area);
    // the text area took the focus; give it back to the button that was pressed
    if (focused && focused !== area && document.contains(focused)) {
      focused.focus();
    }
    return copied;
  }

  function copySecret(trigger) {
    var box = trigger.closest(".secret-value");
    if (!box) {
      return;
    }
    var value = box.getAttribute("data-secret") || "";
    // the label to come back to: read before the first copy turns it into "copied"
    if (!trigger.hasAttribute("data-label-copy")) {
      trigger.setAttribute("data-label-copy", trigger.getAttribute("aria-label") || "");
    }
    var status = box.querySelector('[role="status"]');
    function done(copied) {
      if (!copied) {
        // the reader copies it by hand: show the value and select it
        var text = box.querySelector(".secret-text");
        var toggle = box.querySelector('[data-toggle="secret"]');
        if (text && toggle && text.getAttribute("aria-hidden") === "true") {
          toggleSecret(toggle);
        }
        if (text && window.getSelection) {
          window.getSelection().selectAllChildren(text);
        }
        return;
      }
      var copiedLabel = trigger.getAttribute("data-label-copied") || "";
      setButtonLabel(trigger, copiedLabel, "fa-check");
      if (status) {
        status.textContent = copiedLabel;
      }
      clearTimeout(trigger.copiedTimer);
      trigger.copiedTimer = setTimeout(function() {
        setButtonLabel(trigger, trigger.getAttribute("data-label-copy"), "fa-copy");
        if (status) {
          status.textContent = "";
        }
      }, 2000);
    }
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(value).then(function() {
        done(true);
      }, function() {
        done(copyWithCommand(value));
      });
    } else {
      done(copyWithCommand(value));
    }
  }

  // ---- logout -------------------------------------------------------------------------------
  // The bundled theme does not show a history entry written before the last logout, whose address holds
  // what that user searched for (markLogout() in themes/bootstrap/assets/router.js). A logout from the
  // header is counted under the same key; "." of its "<context path>/logout" is the theme's basePath().
  function countLogout(link) {
    try {
      var key = "fess.logoutCount:" + new URL(".", link.href).pathname;
      localStorage.setItem(key, String((Number(localStorage.getItem(key)) || 0) + 1));
    } catch (e) {
      // storage unavailable: the theme cannot read a count either
    }
  }

  // ---- delegated handlers --------------------------------------------------------------------
  document.addEventListener("click", function(event) {
    var target = event.target;
    if (!(target instanceof Element)) {
      return;
    }
    var logout = target.closest('.main-header a[href$="/logout"]');
    if (logout) {
      countLogout(logout);
      return;
    }
    var trigger = target.closest('[data-toggle="modal"]');
    if (trigger) {
      var modal = byHash(trigger);
      if (modal) {
        event.preventDefault();
        showModal(modal, trigger);
      }
      return;
    }
    if (openModal && (target.closest('[data-dismiss="modal"]') || target === openModal)) {
      hideModal();
      return;
    }
    trigger = target.closest('[data-toggle="secret"]');
    if (trigger) {
      event.preventDefault();
      toggleSecret(trigger);
      return;
    }
    trigger = target.closest('[data-toggle="copy-secret"]');
    if (trigger) {
      event.preventDefault();
      copySecret(trigger);
      return;
    }
    trigger = target.closest('[data-toggle="collapse"]');
    if (trigger) {
      event.preventDefault();
      toggleCollapse(trigger);
      return;
    }
    trigger = target.closest('[data-toggle="tab"]');
    if (trigger) {
      event.preventDefault();
      activateTab(trigger);
      return;
    }
    trigger = target.closest('[data-widget="pushmenu"]');
    if (trigger) {
      event.preventDefault();
      togglePushMenu(trigger);
      return;
    }
    trigger = target.closest('[data-widget="treeview"] .has-treeview > .nav-link');
    if (trigger) {
      event.preventDefault();
      toggleTreeview(trigger);
      return;
    }
    // the dimmed page behind the opened side menu on a narrow screen
    if (target === document.body && document.body.classList.contains("sidebar-open")) {
      document.body.classList.remove("sidebar-open");
      return;
    }
    // a list row opens its details
    var row = target.closest(".table tr[data-href]");
    if (row) {
      document.location = row.getAttribute("data-href");
    }
  });

  document.addEventListener("keydown", function(event) {
    // The side menu is a drawer only on a narrow screen; on a wide one Escape belongs to the field that has the focus.
    if (event.key === "Escape" && !event.isComposing && !openModal && document.body.classList.contains("sidebar-open")
        && window.matchMedia && window.matchMedia(NARROW).matches) {
      document.body.classList.remove("sidebar-open");
      var opener = document.querySelector('[data-widget="pushmenu"]');
      if (opener) {
        opener.setAttribute("aria-expanded", "false");
        opener.focus();
      }
      return;
    }
    if (openModal) {
      if (event.key === "Escape") {
        hideModal();
      } else if (event.key === "Tab") {
        trapFocus(event);
      }
      return;
    }
    var target = event.target;
    if (!(target instanceof Element)) {
      return;
    }

    // A key with a modifier belongs to the browser (Alt+Left is Back, Cmd+Left is Back on a Mac, Ctrl+Home scrolls).
    var tab = event.altKey || event.ctrlKey || event.metaKey || event.shiftKey ? null : target.closest('[data-toggle="tab"]');
    if (tab && (event.key === " " || /^(ArrowLeft|ArrowRight|Home|End)$/.test(event.key))) {
      if (event.key === " ") {
        activateTab(tab);
        event.preventDefault();
      } else if (moveTab(tab, event.key)) {
        event.preventDefault();
      }
      return;
    }

    // A link that is announced as a button (the groups of the side menu) opens with Space too. A held key
    // opens it once, and a combination with a modifier is left to the browser.
    if (event.key === " " && target.matches('a[role="button"]') && !event.altKey && !event.ctrlKey && !event.metaKey && !event.shiftKey) {
      event.preventDefault();
      if (!event.repeat) {
        target.click();
      }
      return;
    }

    // A row that is announced as a button opens with Enter or Space, like a button.
    if (target.matches(".table tr[data-href]")) {
      if (event.key === "Enter" || event.key === " ") {
        event.preventDefault();
        document.location = target.getAttribute("data-href");
      }
      return;
    }

    // Enter in a field presses the primary button of its form: Search on a list, Create or Update
    // on an edit form. Without this the browser would press the first submit button, which is Back.
    if (event.key === "Enter" && target.matches("section.content input") && !target.matches(NO_ENTER_SUBMIT)) {
      // Enter that confirms an IME composition
      if (event.isComposing || event.keyCode === 229) {
        return;
      }
      var form = target.closest("form");
      var submit = form && form.querySelector("input#submit:not(:disabled), button#submit:not(:disabled), .btn-primary[type=submit]:not(:disabled)");
      if (submit) {
        submit.click();
      }
      // ignore enter key down
      event.preventDefault();
    }
  });

  // ---- page preparation ----------------------------------------------------------------------
  // Where the screen puts the cursor when it opens: on the field that the server refused, else on the
  // message that tells a form was saved (the page is a new one after the redirect, so the cursor would
  // stay on the document), else on the first field - except under a finger, where a focused field
  // opens the on-screen keyboard over the form before anybody asked for it.
  function focusFirstField() {
    var first = document.querySelector(':is(.login-box, section.content) :is(input[type="text"], select, textarea)');
    var error = document.querySelector(".form-group .has-error");
    var errorField = error && error.nextElementSibling;
    var message = document.querySelector("section.content .alert-success");
    var touch = !!(window.matchMedia && window.matchMedia("(pointer: coarse)").matches);
    if (errorField && errorField.matches("input, select, textarea")) {
      errorField.focus();
    } else if (message) {
      message.setAttribute("tabindex", "-1");
      message.focus();
    } else if (first && !touch) {
      first.focus();
    }
  }

  // The date range is one text field on the server ("yyyy-MM-dd HH:mm - yyyy-MM-dd HH:mm"); it is
  // filled from two native date-time inputs.
  var RANGE_SEPARATOR = " - ";

  function toLocalValue(text) {
    var match = /^\s*(\d{4}-\d{2}-\d{2})[ T](\d{2}:\d{2})\s*$/.exec(text || "");
    return match ? match[1] + "T" + match[2] : "";
  }

  function toText(value) {
    return value ? value.replace("T", " ") : "";
  }

  function initRangePickers(root) {
    Array.prototype.forEach.call(root.querySelectorAll("input.datetimerange"), function(field) {
      if (field.getAttribute("data-range-ready")) {
        return;
      }
      field.setAttribute("data-range-ready", "true");
      var label = field.id ? document.querySelector('label[for="' + field.id + '"]') : null;
      var name = label ? label.textContent.trim() : "";
      var parts = (field.value || "").split(RANGE_SEPARATOR);

      var box = document.createElement("div");
      box.className = "range-picker";
      // The screen names the two ends (data-label-from, data-label-to); the label of the field alone
      // would give both inputs the same name.
      var ends = [field.getAttribute("data-label-from"), field.getAttribute("data-label-to")];
      var inputs = [parts[0], parts[1]].map(function(value, index) {
        var input = document.createElement("input");
        input.type = "datetime-local";
        input.step = 60;
        input.className = "form-control";
        input.value = toLocalValue(value);
        var inputName = [name, ends[index]].filter(Boolean).join(" ");
        if (inputName) {
          input.setAttribute("aria-label", inputName);
        }
        return input;
      });
      var separator = document.createElement("span");
      separator.className = "range-sep";
      separator.setAttribute("aria-hidden", "true");
      separator.textContent = "–";
      box.appendChild(inputs[0]);
      box.appendChild(separator);
      box.appendChild(inputs[1]);

      function sync() {
        var start = toText(inputs[0].value);
        var end = toText(inputs[1].value);
        field.value = start || end ? start + RANGE_SEPARATOR + end : "";
      }
      inputs[0].addEventListener("change", sync);
      inputs[1].addEventListener("change", sync);

      field.type = "hidden";
      field.parentNode.insertBefore(box, field);
    });
  }

  // ---- form layout: short fields side by side, long forms in tabs ------------------------------
  function fieldCell(row) {
    return Array.prototype.filter.call(row.children, function(child) {
      return /(^|\s)col-/.test(child.className) && !child.classList.contains("col-form-label");
    })[0];
  }

  // A row is compact when its field is short: an inline cell, a toggle or a lone select.
  function isCompactRow(row) {
    if (!row.matches(".form-group.row") || !row.querySelector(".col-form-label")) {
      return false;
    }
    var cell = fieldCell(row);
    if (!cell || cell.querySelector("textarea, table, .alert")) {
      return false;
    }
    if (cell.classList.contains("form-inline") || cell.querySelector(".form-check")) {
      return true;
    }
    return cell.querySelectorAll("select").length === 1 && !cell.querySelector("input:not([type=hidden])");
  }

  function groupCompactRows(root) {
    var parents = [];
    Array.prototype.forEach.call(root.querySelectorAll(".form-group.row"), function(row) {
      if (parents.indexOf(row.parentNode) < 0) {
        parents.push(row.parentNode);
      }
    });
    parents.forEach(function(parent) {
      if (parent.classList.contains("form-compact-grid")) {
        return;
      }
      var run = [];
      function flush() {
        if (run.length > 1) {
          var grid = document.createElement("div");
          grid.className = "form-compact-grid";
          parent.insertBefore(grid, run[0]);
          run.forEach(function(row) {
            grid.appendChild(row);
          });
        }
        run = [];
      }
      Array.prototype.slice.call(parent.children).forEach(function(child) {
        if (isCompactRow(child)) {
          run.push(child);
        } else {
          flush();
        }
      });
      flush();
    });
  }

  var sectionCount = 0;

  // The texts of the messages in a pane: one entry per message (a field's error list holds one <li> each), blanks left out.
  function errorMessages(pane) {
    var texts = [];
    Array.prototype.forEach.call(pane.querySelectorAll(".has-error, .alert-danger"), function(box) {
      var items = box.querySelectorAll("li");
      Array.prototype.forEach.call(items.length ? items : [box], function(item) {
        var text = (item.textContent || "").replace(/\s+/g, " ").trim();
        if (text && texts.indexOf(text) < 0) {
          texts.push(text);
        }
      });
    });
    return texts.join("; ");
  }

  // The heading of a section: h2 on a screen whose sections sit right under the page title, h3 on one
  // whose card has its own h2 title. The page decides the level, so any of them splits a card body.
  var SECTION_HEAD = /^H[2-4]$/;

  // A card body whose headings split it into sections becomes tabs; the headings are the tab
  // titles. Anything before the first heading (messages) stays above the tabs.
  function buildSectionTabs(root) {
    Array.prototype.forEach.call(root.querySelectorAll(".card-body"), function(body) {
      var heads = Array.prototype.filter.call(body.children, function(child) {
        return SECTION_HEAD.test(child.tagName);
      });
      if (heads.length < 2 || body.getAttribute("data-sections-ready")) {
        return;
      }
      body.setAttribute("data-sections-ready", "true");
      sectionCount += 1;
      var nav = document.createElement("ul");
      nav.className = "nav nav-tabs form-tabs";
      nav.setAttribute("role", "tablist");
      var content = document.createElement("div");
      content.className = "tab-content";
      body.insertBefore(nav, heads[0]);
      body.insertBefore(content, heads[0]);

      var firstWithError = null;
      heads.forEach(function(head, index) {
        var id = "section-" + sectionCount + "-" + index;
        var pane = document.createElement("div");
        pane.className = "tab-pane";
        pane.id = id;
        pane.setAttribute("role", "tabpanel");
        pane.setAttribute("aria-labelledby", id + "-tab");
        var nodes = [head];
        for (var node = head.nextElementSibling; node && !SECTION_HEAD.test(node.tagName); node = node.nextElementSibling) {
          nodes.push(node);
        }
        nodes.forEach(function(node) {
          pane.appendChild(node);
        });
        head.classList.add("section-title");
        content.appendChild(pane);

        var item = document.createElement("li");
        item.className = "nav-item";
        item.setAttribute("role", "presentation");
        var link = document.createElement("a");
        link.className = "nav-link";
        link.id = id + "-tab";
        link.href = "#" + id;
        link.setAttribute("data-toggle", "tab");
        link.setAttribute("role", "tab");
        link.setAttribute("aria-controls", id);
        link.textContent = head.textContent.trim();
        item.appendChild(link);
        nav.appendChild(item);

        if (pane.querySelector(".has-error, .alert-danger")) {
          link.classList.add("has-error");
          // the red dot after the title is not enough for a screen reader or a colour-blind reader: the messages are the tab's description
          var messages = errorMessages(pane);
          if (messages) {
            link.setAttribute("title", messages);
          }
          firstWithError = firstWithError || link;
        }
      });
      activateTab(firstWithError || nav.querySelector(".nav-link"));
    });
  }

  // A field the browser refuses to submit must not stay hidden in another tab.
  function revealInvalidField(event) {
    var pane = event.target.closest && event.target.closest(".tab-pane");
    if (pane && !pane.classList.contains("active")) {
      var link = document.getElementById(pane.id + "-tab");
      if (link) {
        activateTab(link);
      }
    }
  }

  // A card footer that holds no control and no text (a list without rows leaves its buttons out) would
  // be an empty bar under the card body.
  function hideEmptyFooters(root) {
    Array.prototype.forEach.call(root.querySelectorAll(".card-footer"), function(footer) {
      if (!footer.querySelector("button, a[href], input:not([type=hidden]), select, textarea") && !footer.textContent.trim()) {
        footer.hidden = true;
      }
    });
  }

  function initFormLayout(root) {
    hideEmptyFooters(root);
    groupCompactRows(root);
    buildSectionTabs(root);
  }

  // A link to a tab (#section-1-3) opens it; the tabs are built by initFormLayout, so this runs after it.
  // A tab that holds an error stays the one that is shown when the page loads: the reader has to see the error.
  function openTabOfAddress(keepErrorTab) {
    var id;
    try {
      id = decodeURIComponent((location.hash || "").slice(1));
    } catch (e) {
      return; // a malformed address (#%) names nothing
    }
    var pane = id ? document.getElementById(id) : null;
    var link = pane && pane.classList.contains("tab-pane") ? document.getElementById(id + "-tab") : null;
    var nav = link && link.closest(".nav");
    if (link && !(keepErrorTab === true && nav && nav.querySelector(".has-error"))) {
      activateTab(link);
    }
  }

  // The state of the side menu is told from the start, not only after the first click.
  function initMenuState() {
    Array.prototype.forEach.call(document.querySelectorAll('[data-widget="treeview"] .has-treeview > .nav-link'), function(link) {
      link.setAttribute("aria-expanded", link.parentElement.classList.contains("menu-open") ? "true" : "false");
    });
    Array.prototype.forEach.call(document.querySelectorAll('[data-widget="pushmenu"]'), function(button) {
      var narrow = window.matchMedia && window.matchMedia(NARROW).matches;
      var open = narrow ? document.body.classList.contains("sidebar-open") : !document.body.classList.contains("sidebar-collapse");
      button.setAttribute("aria-expanded", open ? "true" : "false");
    });
  }

  // Only the selected tab of a tab list is in the tab order; the arrow keys move between the others.
  function initTabStops() {
    Array.prototype.forEach.call(document.querySelectorAll('.nav [data-toggle="tab"].active'), function(selected) {
      Array.prototype.forEach.call(selected.closest(".nav").querySelectorAll('[data-toggle="tab"]'), function(link) {
        link.setAttribute("tabindex", link === selected ? "0" : "-1");
      });
    });
  }

  // The message the server writes beside a refused field belongs to that field: the field names it as
  // its description and says it is invalid, so a screen reader reads the refusal when the cursor is in
  // the field (the message itself is announced only when it appears, not when the page is opened).
  var errorCount = 0;

  function freeId(base) {
    var id = base;
    for (var n = 2; document.getElementById(id); n += 1) {
      id = base + "-" + n;
    }
    return id;
  }

  // The fields a refusal belongs to: the field after the list, or the two inputs that stand in for a
  // date range (the field the server wrote is hidden by then).
  function fieldsOfError(list) {
    var next = list.nextElementSibling;
    if (next && next.matches(".range-picker")) {
      return Array.prototype.slice.call(next.querySelectorAll("input"));
    }
    return next && next.matches("input:not([type=hidden]), select, textarea") ? [next] : [];
  }

  function linkErrorsToFields(root) {
    Array.prototype.forEach.call(root.querySelectorAll(".form-group ul.has-error"), function(list) {
      var fields = fieldsOfError(list);
      if (!fields.length) {
        return;
      }
      if (!list.id) {
        errorCount += 1;
        var owner = list.nextElementSibling.matches(".range-picker") ? list.nextElementSibling.nextElementSibling : fields[0];
        list.id = freeId("error-" + (owner && owner.id ? owner.id : "field-" + errorCount));
      }
      fields.forEach(function(field) {
        var ids = (field.getAttribute("aria-describedby") || "").split(/\s+/).filter(Boolean);
        if (ids.indexOf(list.id) < 0) {
          ids.push(list.id);
          field.setAttribute("aria-describedby", ids.join(" "));
        }
        field.setAttribute("aria-invalid", "true");
      });
    });
  }

  // ---- data store example ----------------------------------------------------------------------
  // The data store screen offers the example of the selected handler. It fills only fields which are empty
  // or still hold what it put there itself, so typed text is never replaced. An example of a data store which
  // syncs permissions also empties the default permission, which would leave its documents public.
  function normalize(text) {
    return String(text || "").replace(/\r\n?/g, "\n").trim();
  }

  function initDataStoreExample(root) {
    var button = root.querySelector("#insertExample");
    var handler = root.querySelector("#handlerName");
    var parameters = root.querySelector("#handlerParameter");
    var script = root.querySelector("#handlerScript");
    var permissions = root.querySelector("#permissions");
    if (!button || !handler || !parameters || !script || !permissions) {
      return;
    }
    // the box is hidden, not the button: the style of .btn overrides the hidden attribute
    var box = root.querySelector("#insertExampleBox");
    var refused = root.querySelector("#insertExampleRefused");
    var cleared = root.querySelector("#permissionsCleared");
    var defaultPermission = normalize(button.getAttribute("data-default-permission"));
    var insertedParameters = null;
    var insertedScript = null;
    var permissionRemoved = false;

    function selected() {
      return Array.prototype.filter.call(root.querySelectorAll("template[data-handler]"), function(template) {
        return template.getAttribute("data-handler") === handler.value;
      })[0];
    }

    // the script_type line of a new data config is not text the operator typed
    function scriptTypeLines() {
      return normalize(parameters.value).split("\n").filter(function(line) {
        return line.indexOf("script_type=") === 0;
      });
    }

    function parametersUntouched() {
      var value = normalize(parameters.value);
      return value === insertedParameters || value.split("\n").every(function(line) {
        return !line.trim() || line.indexOf("script_type=") === 0;
      });
    }

    function scriptUntouched() {
      var value = normalize(script.value);
      return !value || value === insertedScript;
    }

    function refresh() {
      box.hidden = !selected();
      refused.hidden = true;
    }

    button.addEventListener("click", function() {
      var template = selected();
      if (!template) {
        return;
      }
      if (!parametersUntouched() || !scriptUntouched()) {
        refused.hidden = false;
        return;
      }
      refused.hidden = true;
      parameters.value = scriptTypeLines().concat(normalize(template.getAttribute("data-parameters"))).join("\n");
      script.value = normalize(template.getAttribute("data-script"));
      insertedParameters = normalize(parameters.value);
      insertedScript = normalize(script.value);

      if (template.getAttribute("data-clear-permission") === "true") {
        if (defaultPermission && normalize(permissions.value) === defaultPermission) {
          permissions.value = "";
          permissionRemoved = true;
        }
        cleared.hidden = !(permissionRemoved && !normalize(permissions.value));
      } else {
        if (permissionRemoved && !normalize(permissions.value)) {
          permissions.value = defaultPermission;
        }
        permissionRemoved = false;
        cleared.hidden = true;
      }
    });
    permissions.addEventListener("input", function() {
      cleared.hidden = true;
    });
    handler.addEventListener("change", refresh);
    refresh();
  }

  function init() {
    initFormLayout(document);
    initDataStoreExample(document);
    initRangePickers(document);
    linkErrorsToFields(document);
    initMenuState();
    openTabOfAddress(true);
    initTabStops();
    focusFirstField();
  }

  document.addEventListener("invalid", revealInvalidField, true);
  window.addEventListener("hashchange", function() {
    openTabOfAddress(false);
  });

  window.FessAdmin = { init: init };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
