(function (global) {
  "use strict";

  var titleInput = document.getElementById("noteTitle");
  var bodyEl = document.getElementById("noteBody");
  var metaEl = document.getElementById("noteMeta");
  var noteEl = document.getElementById("note");
  var placeholderEl = document.getElementById("placeholder");
  var saveButton = document.getElementById("saveButton");
  var copyButton = document.getElementById("copyButton");
  var current = null;
  var savedTitle = "";

  function formatDate(value) {
    if (!value) return "";
    var date = new Date(value);
    if (isNaN(date.getTime())) return "";
    return date.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" });
  }

  function render(note) {
    current = note;
    savedTitle = note.title || "";
    placeholderEl.hidden = true;
    noteEl.hidden = false;
    document.body.setAttribute("data-view", "note");
    titleInput.value = savedTitle;
    bodyEl.textContent = note.content || "";
    metaEl.textContent = [note.label, formatDate(note.updatedAt)].filter(Boolean).join("  ·  ");
    saveButton.disabled = true;
    titleInput.readOnly = !global.Store.get().editable;
  }

  function open(id) {
    global.Api.note(id).then(render).catch(function () {
      global.Toast.show("Could not open that note.");
    });
  }

  titleInput.addEventListener("input", function () {
    saveButton.disabled = titleInput.value.trim() === savedTitle.trim() ||
      titleInput.value.trim().length === 0;
  });

  saveButton.addEventListener("click", function () {
    if (!current) return;
    var title = titleInput.value.trim();
    saveButton.disabled = true;
    global.Api.rename(current.id, title).then(function () {
      savedTitle = title;
      current.title = title;
      global.Store.replaceNote(current.id, { title: title });
      global.Toast.show("Saved.");
    }).catch(function () {
      global.Toast.show("The phone did not accept that rename.");
      saveButton.disabled = false;
    });
  });

  copyButton.addEventListener("click", function () {
    if (!current) return;
    var text = (current.title || "") + "\n\n" + (current.content || "");
    global.Clipboard.copy(text, "Note copied.");
  });

  global.Editor = {
    open: open,
    close: function () {
      current = null;
      noteEl.hidden = true;
      placeholderEl.hidden = false;
      document.body.setAttribute("data-view", "list");
    }
  };
})(window);
