(function (global) {
  "use strict";

  var COLOURS = [
    { index: 0, name: "Default", hex: "" },
    { index: 1, name: "Red", hex: "#85222E" },
    { index: 2, name: "Terracotta", hex: "#803926" },
    { index: 3, name: "Mustard", hex: "#8A5E19" },
    { index: 4, name: "Olive", hex: "#2C5535" },
    { index: 5, name: "Teal", hex: "#146252" },
    { index: 6, name: "Brown", hex: "#4C3529" },
    { index: 7, name: "Blue", hex: "#1F4C68" },
    { index: 8, name: "Purple", hex: "#4B2354" },
    { index: 9, name: "Indigo", hex: "#232B5C" },
    { index: 10, name: "Berry", hex: "#4A1E36" },
    { index: 11, name: "Slate", hex: "#2C3440" }
  ];

  var titleInput = document.getElementById("noteTitle");
  var bodyEl = document.getElementById("noteBody");
  var metaEl = document.getElementById("noteMeta");
  var noteEl = document.getElementById("note");
  var placeholderEl = document.getElementById("placeholder");
  var saveButton = document.getElementById("saveButton");
  var copyButton = document.getElementById("copyButton");
  var colourRow = document.getElementById("colourRow");
  var tagInput = document.getElementById("tagInput");
  var tagList = document.getElementById("tagList");

  var drawingSurface = document.getElementById("drawingSurface");
  var draft = { id: "0", title: "", content: "", colorIndex: 0, tags: [], pinned: false };
  var drawingMode = false;
  var dirty = false;

  function markDirty() {
    dirty = true;
    saveButton.disabled = false;
  }

  function renderColours() {
    colourRow.textContent = "";
    COLOURS.forEach(function (colour) {
      var button = document.createElement("button");
      button.type = "button";
      button.className = "swatch" + (colour.hex ? "" : " is-default");
      button.title = colour.name;
      button.setAttribute("aria-label", colour.name);
      button.setAttribute("aria-pressed", draft.colorIndex === colour.index ? "true" : "false");
      if (colour.hex) button.style.background = colour.hex;
      button.addEventListener("click", function () {
        draft.colorIndex = colour.index;
        renderColours();
        markDirty();
      });
      colourRow.appendChild(button);
    });
  }

  function renderTags() {
    tagList.textContent = "";
    draft.tags.forEach(function (tag, position) {
      var chip = document.createElement("span");
      chip.className = "tag-chip";
      chip.appendChild(document.createTextNode(tag));
      var remove = document.createElement("button");
      remove.type = "button";
      remove.setAttribute("aria-label", "Remove " + tag);
      remove.textContent = "×";
      remove.addEventListener("click", function () {
        draft.tags.splice(position, 1);
        renderTags();
        markDirty();
      });
      chip.appendChild(remove);
      tagList.appendChild(chip);
    });
  }

  function fill(note) {
    draft = {
      id: String(note.id || "0"),
      title: note.title || "",
      content: note.content || "",
      colorIndex: note.colorIndex || 0,
      tags: (note.tags || "").split(",").filter(function (tag) { return tag.trim() !== ""; }),
      pinned: !!note.pinned
    };
    dirty = false;
    placeholderEl.hidden = true;
    noteEl.hidden = false;
    document.body.setAttribute("data-view", "note");
    titleInput.value = draft.title;
    drawingMode = global.DrawingFormat.isDrawing(draft.content);
    bodyEl.hidden = drawingMode;
    drawingSurface.hidden = !drawingMode;
    if (drawingMode) {
      global.DrawingEditor.load(draft.content);
    } else {
      bodyEl.value = draft.content;
    }
    metaEl.textContent = note.updatedAt
      ? "Last modified " + new Date(note.updatedAt).toLocaleDateString()
      : "New note";
    saveButton.disabled = true;
    renderColours();
    renderTags();
  }

  function open(id) {
    global.Api.note(id).then(fill).catch(function () {
      global.Toast.show("Could not open that note.");
    });
  }

  function startNewDrawing() {
    fill({ id: "0", title: "", content: "", colorIndex: 0, tags: "", pinned: false });
    drawingMode = true;
    bodyEl.hidden = true;
    drawingSurface.hidden = false;
    global.DrawingEditor.reset();
    metaEl.textContent = "New drawing";
    markDirty();
  }

  function startNew() {
    fill({ id: "0", title: "", content: "", colorIndex: 0, tags: "", pinned: false });
    metaEl.textContent = "New note";
    titleInput.focus();
  }

  titleInput.addEventListener("input", markDirty);
  bodyEl.addEventListener("input", markDirty);

  tagInput.addEventListener("keydown", function (event) {
    if (event.key !== "Enter") return;
    event.preventDefault();
    var value = tagInput.value.trim();
    if (!value || draft.tags.indexOf(value) !== -1) return;
    draft.tags.push(value);
    tagInput.value = "";
    renderTags();
    markDirty();
  });

  saveButton.addEventListener("click", function () {
    saveButton.disabled = true;
    var payload = {
      id: draft.id,
      title: titleInput.value.trim(),
      content: drawingMode ? global.DrawingEditor.content() : bodyEl.value,
      colorIndex: draft.colorIndex,
      tags: draft.tags,
      pinned: draft.pinned
    };
    global.Api.save(payload).then(function (result) {
      draft.id = String(result.id || draft.id);
      if (drawingMode) global.DrawingEditor.markSaved();
      dirty = false;
      metaEl.textContent = "Saved to Elite Memo Pro";
      global.Toast.show("Saved.");
    }).catch(function (error) {
      global.Toast.show(error.message || "Could not save.");
      saveButton.disabled = false;
    });
  });

  copyButton.addEventListener("click", function () {
    global.Clipboard.copy(titleInput.value + "\n\n" + bodyEl.value, "Note copied.");
  });

  global.Editor = {
    open: open,
    startNew: startNew,
    startNewDrawing: startNewDrawing,
    close: function () {
      noteEl.hidden = true;
      placeholderEl.hidden = false;
      document.body.setAttribute("data-view", "list");
    }
  };
})(window);
