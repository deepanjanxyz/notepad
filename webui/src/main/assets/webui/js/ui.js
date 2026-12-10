(function (global) {
  "use strict";

  var listEl = document.getElementById("noteList");
  var emptyEl = document.getElementById("emptyState");
  var counterEl = document.getElementById("counter");
  var menuEl = document.getElementById("menu");
  var selectionBar = document.getElementById("selectionBar");
  var selectionCount = document.getElementById("selectionCount");
  var toastEl = document.getElementById("toast");
  var toastTimer = 0;
  var menuTarget = null;
  var pressTimer = 0;
  var COLOUR_HEX = [
    "", "#85222E", "#803926", "#8A5E19", "#2C5535", "#146252",
    "#4C3529", "#1F4C68", "#4B2354", "#232B5C", "#4A1E36", "#2C3440"
  ];

  function toast(message) {
    toastEl.textContent = message;
    toastEl.hidden = false;
    global.clearTimeout(toastTimer);
    toastTimer = global.setTimeout(function () { toastEl.hidden = true; }, 2200);
  }

  function copy(text, message) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(function () { toast(message); },
        function () { toast("Could not copy."); });
      return;
    }
    var area = document.createElement("textarea");
    area.value = text;
    area.setAttribute("readonly", "true");
    area.style.position = "fixed";
    area.style.opacity = "0";
    document.body.appendChild(area);
    area.select();
    try { document.execCommand("copy"); toast(message); } catch (error) { toast("Could not copy."); }
    document.body.removeChild(area);
  }

  function openMenu(x, y, id) {
    menuTarget = id;
    menuEl.hidden = false;
    var width = menuEl.offsetWidth;
    var height = menuEl.offsetHeight;
    menuEl.style.left = Math.min(x, global.innerWidth - width - 8) + "px";
    menuEl.style.top = Math.min(y, global.innerHeight - height - 8) + "px";
  }

  function closeMenu() {
    menuEl.hidden = true;
    menuTarget = null;
  }

  function rowFor(note) {
    var item = document.createElement("li");
    var button = document.createElement("button");
    button.type = "button";
    button.className = "note-row";
    button.dataset.id = note.id;
    button.setAttribute("aria-current", global.Store.get().currentId === note.id ? "true" : "false");
    button.setAttribute("aria-selected", global.Store.isSelected(note.id) ? "true" : "false");

    var title = document.createElement("span");
    title.className = "note-row-title";
    if (note.colorIndex) {
      var dot = document.createElement("span");
      dot.className = "note-row-dot";
      dot.style.background = COLOUR_HEX[note.colorIndex] || "transparent";
      title.appendChild(dot);
    }
    if (note.pinned) {
      var badge = document.createElement("span");
      badge.className = "badge";
      badge.textContent = "pin";
      title.appendChild(badge);
    }
    title.appendChild(document.createTextNode(note.title || "Untitled"));

    var meta = document.createElement("span");
    meta.className = "note-row-meta";
    meta.textContent = [note.label, note.updatedAt ? new Date(note.updatedAt).toLocaleDateString() : ""]
      .filter(Boolean).join("  ·  ");

    button.appendChild(title);
    button.appendChild(meta);
    if (note.preview) {
      var preview = document.createElement("span");
      preview.className = "note-row-preview";
      preview.textContent = note.preview;
      button.appendChild(preview);
    }

    button.addEventListener("click", function (event) {
      if (global.Store.get().selection.length > 0 || event.metaKey || event.ctrlKey) {
        global.Store.toggleSelection(note.id);
        return;
      }
      global.Store.open(note.id);
      global.Editor.open(note.id);
    });

    button.addEventListener("contextmenu", function (event) {
      event.preventDefault();
      openMenu(event.clientX, event.clientY, note.id);
    });

    button.addEventListener("pointerdown", function (event) {
      if (event.pointerType === "mouse") return;
      pressTimer = global.setTimeout(function () {
        openMenu(event.clientX, event.clientY, note.id);
      }, 450);
    });

    ["pointerup", "pointercancel", "pointerleave"].forEach(function (name) {
      button.addEventListener(name, function () { global.clearTimeout(pressTimer); });
    });

    item.appendChild(button);
    return item;
  }

  function render(state) {
    var notes = global.Store.visible();
    var fragment = document.createDocumentFragment();
    notes.forEach(function (note) { fragment.appendChild(rowFor(note)); });
    listEl.textContent = "";
    listEl.appendChild(fragment);
    emptyEl.hidden = notes.length > 0;
    counterEl.textContent = notes.length + (notes.length === 1 ? " note" : " notes");

    var selected = state.selection.length;
    selectionBar.hidden = selected === 0;
    selectionCount.textContent = selected + " selected";
  }

  menuEl.addEventListener("click", function (event) {
    var action = event.target.dataset ? event.target.dataset.action : null;
    if (!action || !menuTarget) return;
    var id = menuTarget;
    var note = global.Store.find(id);
    closeMenu();
    if (!note) return;
    if (action === "open") {
      global.Store.open(id);
      global.Editor.open(id);
    } else if (action === "copy-title") {
      copy(note.title || "", "Title copied.");
    } else if (action === "copy-body") {
      global.Api.note(id).then(function (full) {
        copy(full.content || "", "Text copied.");
      });
    } else if (action === "pin") {
      global.Api.pin(id, !note.pinned).then(reload).catch(failed);
    } else if (action === "archive") {
      global.Api.archive(id).then(reload).catch(failed);
    } else if (action === "trash") {
      global.Api.trash(id).then(reload).catch(failed);
    } else if (action === "select") {
      global.Store.toggleSelection(id);
    }
  });

  document.addEventListener("click", function (event) {
    if (!menuEl.hidden && !menuEl.contains(event.target)) closeMenu();
  });

  document.addEventListener("keydown", function (event) {
    if (event.key === "Escape") {
      closeMenu();
      global.Store.clearSelection();
    }
  });

  document.getElementById("copySelection").addEventListener("click", function () {
    var state = global.Store.get();
    var titles = state.notes
      .filter(function (note) { return state.selection.indexOf(note.id) !== -1; })
      .map(function (note) { return note.title || "Untitled"; });
    copy(titles.join("\n"), titles.length + " titles copied.");
  });

  document.getElementById("clearSelection").addEventListener("click", function () {
    global.Store.clearSelection();
  });

  function reload() {
    global.Api.notes().then(function (payload) {
      global.Store.setNotes(payload.notes, payload.editable);
    }).catch(failed);
  }

  function failed(error) {
    toast(error && error.message ? error.message : "That did not work.");
  }

  document.getElementById("newNoteButton").addEventListener("click", function () {
    global.Editor.startNew();
  });

  document.getElementById("newDrawingButton").addEventListener("click", function () {
    global.Editor.startNewDrawing();
  });

  global.Store.subscribe(render);
  global.Toast = { show: toast };
  global.Clipboard = { copy: copy };
  global.UI = { render: render, closeMenu: closeMenu };
})(window);
