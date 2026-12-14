// Import the generated WebAssembly bindings. `WebApp` and `load_drawing` are named exports;
// the class must be constructed from that binding, not from the object `init()` resolves to.
// Using `new wasm.WebApp()` is what produced "webapp is not a constructor" in the browser.
import init, { WebApp, load_drawing } from "../pkg/elite_memo_web.js";

const el = (id) => document.getElementById(id);

const COLOURS = [
  "Default", "Red", "Terracotta", "Mustard", "Olive", "Teal",
  "Brown", "Blue", "Purple", "Indigo", "Berry", "Slate"
];
const COLOUR_HEX = [
  "", "#85222E", "#803926", "#8A5E19", "#2C5535", "#146252",
  "#4C3529", "#1F4C68", "#4B2354", "#232B5C", "#4A1E36", "#2C3440"
];
const DRAW_COLOURS = [
  "#1B1B1F", "#EA4335", "#FBBC04", "#34A853", "#00B0FF", "#AB47BC",
  "#8D6E63", "#FFFFFF", "#1565C0", "#6A1B9A", "#C2185B", "#558B2F"
];

let app = null;
let canvas = null;
let dirty = false;
let lastInk = 0;
let currentDrawing = false;
const selection = new Set();
// Which fields of the open note the user has edited since openNote cleared them.
let noteTouched = { title: false, body: false };
// The note the editor is showing now, or null for a drawing that is not saved yet.
let openNoteId = null;
// Bumped whenever the editor moves to another note, so a late reply cannot land on it.
let editorSession = 0;

function toast(message) {
  const box = el("toast");
  if (!box) return;
  box.textContent = message;
  box.hidden = false;
  // Force a frame so the entrance transition runs even after a previous toast.
  void box.offsetWidth;
  box.classList.add("is-visible");
  clearTimeout(box._timer);
  box._timer = setTimeout(() => {
    box.classList.remove("is-visible");
    box.hidden = true;
  }, 2200);
}

function post(body) {
  return fetch("api/note", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
    credentials: "same-origin"
  }).then((response) => response.json().catch(() => ({})).then((payload) => {
    if (!response.ok || payload.error) throw new Error(payload.error || "Request failed");
    return payload;
  }));
}

async function copy(text, label) {
  try {
    await navigator.clipboard.writeText(text);
    toast(label + " copied.");
  } catch {
    toast("Could not copy.");
  }
}

function setDirty(value) {
  dirty = value;
  const button = el("saveButton");
  if (button) button.disabled = !value;
}

// The page has no autosave, so closing the tab with the save button still lit
// would drop whatever was typed since the last save.
window.addEventListener("beforeunload", (event) => {
  if (!dirty) return;
  event.preventDefault();
  event.returnValue = "";
});

function loadNotes() {
  return fetch("api/notes", { credentials: "same-origin", cache: "no-store" })
    .then((response) => (response.ok ? response.json() : Promise.reject(new Error("HTTP " + response.status))))
    .then((payload) => {
      app.set_notes(JSON.stringify(payload.notes || []));
      el("connection").textContent = payload.editable ? "Connected" : "Read only";
      el("connection").dataset.state = payload.editable ? "online" : "readonly";
      drawList();
    })
    .catch(() => {
      el("connection").textContent = "Not reachable";
      el("connection").dataset.state = "offline";
      // Nothing is coming, so the list must stop claiming it is still loading.
      el("noteList").dataset.loading = "false";
    });
}

function drawList() {
  const list = el("noteList");
  list.innerHTML = app.render_list();
  list.dataset.loading = "false";
  const count = list.children.length;
  el("counter").textContent = count + (count === 1 ? " note" : " notes");
  el("emptyState").hidden = count > 0;
  list.querySelectorAll(".note-row").forEach((row) => {
    if (selection.has(row.dataset.id)) row.setAttribute("aria-selected", "true");
  });
  updateSelectionBar();
}

function updateSelectionBar() {
  const bar = el("selectionBar");
  if (!bar) return;
  bar.hidden = selection.size === 0;
  bar.setAttribute("aria-hidden", String(selection.size === 0));
  el("selectionCount").textContent = selection.size + " selected";
}

function renderTags() {
  const list = el("tagList");
  if (!list) return;
  const tags = app.tags_csv().split(",").map((tag) => tag.trim()).filter(Boolean);
  list.innerHTML = "";
  tags.forEach((tag) => {
    const chip = document.createElement("span");
    chip.className = "tag-chip";
    const label = document.createElement("span");
    label.textContent = tag;
    const remove = document.createElement("button");
    remove.type = "button";
    remove.setAttribute("aria-label", "Remove tag " + tag);
    remove.textContent = "×";
    remove.addEventListener("click", () => {
      app.remove_tag(tag);
      renderTags();
      setDirty(true);
    });
    chip.append(label, remove);
    list.append(chip);
  });
}

function renderColours() {
  const row = el("colourRow");
  if (!row) return;
  row.innerHTML = "";
  COLOUR_HEX.forEach((hex, index) => {
    const swatch = document.createElement("button");
    swatch.type = "button";
    swatch.className = "swatch" + (index === 0 ? " is-default" : "");
    swatch.title = COLOURS[index] || "Colour";
    swatch.setAttribute("aria-label", COLOURS[index] || "Colour");
    swatch.setAttribute("aria-pressed", String(index === app.colour()));
    if (index !== 0) swatch.style.background = hex;
    swatch.addEventListener("click", () => {
      app.set_colour(index);
      row.querySelectorAll(".swatch").forEach((node) =>
        node.setAttribute("aria-pressed", String(node === swatch)));
      setDirty(true);
    });
    row.append(swatch);
  });
}

function renderDrawingColours() {
  const row = el("drawingColours");
  if (!row) return;
  row.innerHTML = "";
  DRAW_COLOURS.forEach((hex, index) => {
    const swatch = document.createElement("button");
    swatch.type = "button";
    swatch.className = "swatch";
    swatch.style.background = hex;
    swatch.title = "Ink " + (index + 1);
    swatch.setAttribute("aria-label", "Ink " + (index + 1));
    swatch.setAttribute("aria-pressed", String(index === 0));
    swatch.addEventListener("click", () => {
      app.set_draw_colour(index);
      lastInk = index;
      app.set_highlighter(false);
      document.querySelectorAll(".drawing-tools [data-tool]").forEach((node) =>
        node.classList.toggle("is-active", node.dataset.tool === "pen"));
      row.querySelectorAll(".swatch").forEach((node) =>
        node.setAttribute("aria-pressed", String(node === swatch)));
    });
    row.append(swatch);
  });
}

function setDrawingTool(tool) {
  document.querySelectorAll(".drawing-tools [data-tool]").forEach((button) =>
    button.classList.toggle("is-active", button.dataset.tool === tool));
  if (tool === "highlighter") {
    app.set_highlighter(true);
  } else if (tool === "eraser") {
    app.set_highlighter(false);
    app.set_draw_colour(7); // white
  } else if (tool === "clear") {
    app.set_highlighter(false);
    app.set_draw_colour(lastInk);
    app.clear_drawing();
    app.paint(canvas);
    setDirty(true);
    document.querySelectorAll(".drawing-tools [data-tool]").forEach((button) =>
      button.classList.toggle("is-active", button.dataset.tool === "pen"));
  } else {
    // The pen gets back the ink the eraser borrowed.
    app.set_highlighter(false);
    app.set_draw_colour(lastInk);
  }
}

function showNote(drawing) {
  document.body.setAttribute("data-view", "note");
  el("note").hidden = false;
  el("placeholder").hidden = true;
  el("note").classList.remove("is-entering");
  void el("note").offsetWidth;
  el("note").classList.add("is-entering");
  el("noteBody").hidden = drawing;
  el("drawingSurface").hidden = !drawing;
  setDirty(false);
}

function openNote(id) {
  const drawing = app.open(id);
  currentDrawing = drawing;
  editorSession += 1;
  openNoteId = String(id);
  showNote(drawing);
  noteTouched = { title: false, body: false };
  el("noteTitle").value = "";
  el("noteBody").value = "";
  renderColours();
  renderTags();
  if (drawing) {
    // Hold the canvas until the stored strokes are in. Strokes drawn in this window would
    // be thrown away by load_drawing when the response lands.
    el("drawingSurface").dataset.loading = "true";
    app.paint(canvas);
  }
  fetch("api/note?id=" + encodeURIComponent(id), { credentials: "same-origin" })
    .then((response) => response.json())
    .then((note) => {
      // The editor has moved on - another note, or a new drawing - so this response is
      // about a note nobody is looking at any more.
      if (openNoteId !== String(id)) {
        delete el("drawingSurface").dataset.loading;
        return;
      }
      // Fill in only the fields the user has edited, not the ones that happen to be empty:
      // typing and then deleting during the request is still an edit. A colour or tag
      // change made while the note was loading must not stop the text from arriving, or
      // the next save would write the blanks that openNote started with.
      if (!noteTouched.title) el("noteTitle").value = note.title || "";
      if (drawing) {
        load_drawing(app, note.content || "");
        app.paint(canvas);
        delete el("drawingSurface").dataset.loading;
      } else if (!noteTouched.body) {
        el("noteBody").value = note.content || "";
      }
      el("noteMeta").textContent = note.updatedAt
        ? "Last modified " + new Date(note.updatedAt).toLocaleDateString()
        : "";
    })
    .catch(() => {
      delete el("drawingSurface").dataset.loading;
      toast("Could not open that note.");
    });
  drawList();
}

function save() {
  const title = el("noteTitle").value;
  const body = el("noteBody").value;
  // Which editor this save belongs to. If the editor has moved to another note by the time
  // the reply lands, the id belongs to a note nobody is looking at any more.
  const session = editorSession;
  const payload = app.save_payload(title, body);
  post(JSON.parse(payload))
    .then((reply) => {
      if (session !== editorSession) {
        // The save landed, but the editor has moved on, so nothing here may touch its
        // fields. The list still has to show the note now rather than at the next poll.
        return loadNotes();
      }
      // Anything typed while the save was in flight is still unsaved, so the note
      // is not reloaded over it.
      const untouched = el("noteTitle").value === title && el("noteBody").value === body;
      setDirty(!untouched);
      toast("Saved.");
      // The id the server gave this note has to be bound before deciding whether to
      // reopen it. Reopening is skipped when the user kept typing, and then nothing else
      // would remember the id - the next save would post none and insert a second copy.
      if (reply && reply.id) app.bind_saved(String(reply.id));
      if (untouched && reply && reply.id) {
        // openNote restores colour and tags from the list snapshot, and the copy in memory
        // still holds the values from before this save. Refresh it first.
        return loadNotes().then(() => {
          // The refresh takes a moment, and typing during it must not be cleared by the
          // reopen, so the edit check is made again once the list is fresh.
          if (session !== editorSession) return;
          const stillUntouched =
            el("noteTitle").value === title && el("noteBody").value === body;
          setDirty(!stillUntouched);
          if (stillUntouched) return openNote(String(reply.id));
        });
      }
      return loadNotes();
    })
    .catch((error) => toast(error.message));
}

function closeNote() {
  editorSession += 1;
  openNoteId = null;
  document.body.setAttribute("data-view", "list");
  el("note").hidden = true;
  el("placeholder").hidden = false;
  setDirty(false);
}

function menuFor(id) {
  const menu = el("menu");
  menu.dataset.id = id;
  menu.hidden = false;
  menu.classList.add("is-visible");
}

function hideMenu() {
  el("menu").hidden = true;
  el("menu").classList.remove("is-visible");
}

function noteById(id) {
  return fetch("api/note?id=" + encodeURIComponent(id), { credentials: "same-origin" })
    .then((response) => response.json());
}

async function start() {
  await init();
  // The bug: init() resolves to the raw module, not an object with a WebApp property.
  app = new WebApp();
  canvas = el("drawingCanvas");

  el("search").addEventListener("input", (event) => {
    clearTimeout(window.__searchTimer);
    window.__searchTimer = setTimeout(() => {
      app.set_query(event.target.value);
      drawList();
    }, 120);
  });

  el("sortSelect").addEventListener("change", (event) => {
    app.set_sort(event.target.value);
    drawList();
  });

  document.querySelectorAll(".chip").forEach((chip) => {
    chip.addEventListener("click", () => {
      document.querySelectorAll(".chip").forEach((other) =>
        other.classList.toggle("is-active", other === chip));
      app.set_filter(chip.dataset.filter);
      drawList();
    });
  });

  el("noteList").addEventListener("click", (event) => {
    const row = event.target.closest(".note-row");
    if (!row) return;
    if (selection.size > 0) {
      if (selection.has(row.dataset.id)) selection.delete(row.dataset.id);
      else selection.add(row.dataset.id);
      drawList();
      return;
    }
    openNote(row.dataset.id);
  });

  el("noteList").addEventListener("contextmenu", (event) => {
    const row = event.target.closest(".note-row");
    if (!row) return;
    event.preventDefault();
    menuFor(row.dataset.id);
    el("menu").style.left = Math.min(event.clientX, window.innerWidth - 190) + "px";
    el("menu").style.top = Math.min(event.clientY, window.innerHeight - 190) + "px";
  });

  let press = 0;
  el("noteList").addEventListener("pointerdown", (event) => {
    if (event.pointerType === "mouse") return;
    const row = event.target.closest(".note-row");
    if (!row) return;
    press = setTimeout(() => menuFor(row.dataset.id), 450);
  });
  ["pointerup", "pointercancel"].forEach((name) =>
    el("noteList").addEventListener(name, () => clearTimeout(press)));

  el("menu").addEventListener("click", (event) => {
    const action = event.target.dataset.action;
    const id = el("menu").dataset.id;
    if (!action || !id) return;
    hideMenu();
    if (action === "open") return openNote(id);
    if (action === "pin") return post({ action: "pin", id: id }).then(loadNotes).catch((e) => toast(e.message));
    if (action === "archive") return post({ action: "archive", id: id }).then(loadNotes).catch((e) => toast(e.message));
    if (action === "trash") return post({ action: "trash", id: id }).then(() => { closeNote(); return loadNotes(); }).catch((e) => toast(e.message));
    if (action === "copy-title" || action === "copy-body") {
      return noteById(id)
        .then((note) => copy(action === "copy-title" ? (note.title || "Untitled") : (note.content || ""), action === "copy-title" ? "Title" : "Note text"))
        .catch((e) => toast(e.message));
    }
    if (action === "select") {
      selection.add(id);
      drawList();
    }
  });

  document.addEventListener("click", (event) => {
    if (!el("menu").hidden && !el("menu").contains(event.target)) hideMenu();
  });

  el("newNoteButton").addEventListener("click", () => {
    app.start_note();
    editorSession += 1;
    currentDrawing = false;
    showNote(false);
    el("noteTitle").value = "";
    el("noteBody").value = "";
    renderColours();
    renderTags();
    setDirty(true);
    el("noteTitle").focus();
  });

  el("newDrawingButton").addEventListener("click", () => {
    app.start_drawing();
    currentDrawing = true;
    // A drawing whose note is still loading must not keep the fresh canvas locked, and its
    // response must not paint itself over this one.
    editorSession += 1;
    openNoteId = null;
    delete el("drawingSurface").dataset.loading;
    showNote(true);
    renderColours();
    renderTags();
    setDrawingTool("pen");
    app.paint(canvas);
    setDirty(true);
  });

  el("saveButton").addEventListener("click", save);
  el("backButton").addEventListener("click", closeNote);

  el("copyButton")?.addEventListener("click", () => {
    const body = currentDrawing ? "" : el("noteBody").value;
    const text = [el("noteTitle").value, body].filter(Boolean).join("\n\n");
    copy(text || "", "Note");
  });

  el("noteTitle").addEventListener("input", () => {
    noteTouched.title = true;
    setDirty(true);
  });
  el("noteBody").addEventListener("input", () => {
    noteTouched.body = true;
    setDirty(true);
  });

  el("themeButton").addEventListener("click", () => {
    const root = document.documentElement;
    const dark = root.getAttribute("data-theme") === "dark" ||
      (!root.getAttribute("data-theme") && matchMedia("(prefers-color-scheme: dark)").matches);
    root.setAttribute("data-theme", dark ? "light" : "dark");
    try { localStorage.setItem("theme", dark ? "light" : "dark"); } catch { /* private mode */ }
  });

  try {
    const saved = localStorage.getItem("theme");
    if (saved) document.documentElement.setAttribute("data-theme", saved);
  } catch { /* private mode */ }

  let painting = false;
  const point = (event) => {
    const box = canvas.getBoundingClientRect();
    return [
      (event.clientX - box.left) * (canvas.width / box.width),
      (event.clientY - box.top) * (canvas.height / box.height)
    ];
  };
  canvas.addEventListener("pointerdown", (event) => {
    painting = true;
    canvas.setPointerCapture(event.pointerId);
    app.begin_stroke(...point(event));
  });
  canvas.addEventListener("pointermove", (event) => {
    if (!painting) return;
    app.extend_stroke(...point(event));
    app.paint(canvas);
  });
  ["pointerup", "pointercancel"].forEach((name) =>
    canvas.addEventListener(name, () => {
      painting = false;
      app.end_stroke();
      setDirty(true);
    }));

  document.querySelectorAll(".drawing-tools [data-tool]").forEach((button) =>
    button.addEventListener("click", () => setDrawingTool(button.dataset.tool)));

  el("tagInput").addEventListener("keydown", (event) => {
    if (event.key !== "Enter") return;
    event.preventDefault();
    const value = event.target.value.trim();
    if (!value) return;
    // The note stores tags as one comma-separated string, so a pasted list has to go
    // in as separate tags or a chip can never be removed again.
    value.split(",").map((tag) => tag.trim()).filter(Boolean).forEach((tag) => app.add_tag(tag));
    event.target.value = "";
    renderTags();
    setDirty(true);
  });

  el("copySelection")?.addEventListener("click", () => {
    Promise.all([...selection].map((id) => noteById(id)))
      .then((notes) => copy(notes.map((note) => note.title || "Untitled").join("\n"), "Titles"))
      .catch((e) => toast(e.message));
  });
  el("clearSelection")?.addEventListener("click", () => {
    selection.clear();
    drawList();
  });

  renderColours();
  renderDrawingColours();
  renderTags();
  document.body.setAttribute("data-view", "list");
  // Tells the watchdog in index.html that the wiring is in place, so it stops warning.
  window.__workspaceStarted = true;
  // If the watchdog already fired, its warning has to come back down.
  if (window.__workspaceRecovered) window.__workspaceRecovered();
  loadNotes();
  setInterval(loadNotes, 60000);
}

start().catch((error) => {
  const connection = el("connection");
  if (connection) {
    connection.textContent = "Workspace failed to load";
    connection.dataset.state = "offline";
  }
  toast("The workspace did not start: " + error.message);
});
