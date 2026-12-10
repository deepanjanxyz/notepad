import init, { WebApp } from "../pkg/elite_memo_web.js";

const el = (id) => document.getElementById(id);
let app = null;

function toast(message) {
  const box = el("toast");
  box.textContent = message;
  box.hidden = false;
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

function loadNotes() {
  return fetch("api/notes", { credentials: "same-origin", cache: "no-store" })
    .then((response) => (response.ok ? response.json() : Promise.reject(new Error("HTTP " + response.status))))
    .then((payload) => {
      app.set_notes(JSON.stringify(payload.notes || []));
      el("connection").textContent = payload.editable ? "Connected" : "Read only";
      drawList();
    })
    .catch(() => { el("connection").textContent = "Not reachable"; });
}

function drawList() {
  const list = el("noteList");
  list.innerHTML = app.render_list();
  el("counter").textContent = list.children.length + " notes";
  el("emptyState").hidden = list.children.length > 0;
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
}

function openNote(id) {
  const drawing = app.open(id);
  showNote(drawing);
  el("noteTitle").value = "";
  el("noteBody").value = "";
  if (drawing) {
    app.paint(el("drawingCanvas"));
  }
  fetch("api/note?id=" + encodeURIComponent(id), { credentials: "same-origin" })
    .then((response) => response.json())
    .then((note) => {
      el("noteTitle").value = note.title || "";
      el("noteBody").value = note.content || "";
      el("noteMeta").textContent = note.updatedAt
        ? "Last modified " + new Date(note.updatedAt).toLocaleDateString()
        : "";
      if (drawing && window.__loadDrawing) window.__loadDrawing(note.content);
    })
    .catch(() => toast("Could not open that note."));
  drawList();
}

function save() {
  const payload = app.save_payload(el("noteTitle").value, el("noteBody").value);
  post(JSON.parse(payload))
    .then(() => { toast("Saved."); return loadNotes(); })
    .catch((error) => toast(error.message));
}

function closeNote() {
  document.body.setAttribute("data-view", "list");
  el("note").hidden = true;
  el("placeholder").hidden = false;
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

async function start() {
  const wasm = await init();
  app = new wasm.WebApp();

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
    if (row) openNote(row.dataset.id);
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
  });

  document.addEventListener("click", (event) => {
    if (!el("menu").hidden && !el("menu").contains(event.target)) hideMenu();
  });

  el("newNoteButton").addEventListener("click", () => {
    app.start_note();
    showNote(false);
    el("noteTitle").value = "";
    el("noteBody").value = "";
    el("noteTitle").focus();
  });

  el("newDrawingButton").addEventListener("click", () => {
    app.start_drawing();
    showNote(true);
    app.paint(el("drawingCanvas"));
  });

  el("saveButton").addEventListener("click", save);
  el("backButton").addEventListener("click", closeNote);

  el("themeButton").addEventListener("click", () => {
    const root = document.documentElement;
    const dark = root.getAttribute("data-theme") === "dark" ||
      (!root.getAttribute("data-theme") && matchMedia("(prefers-color-scheme: dark)").matches);
    root.setAttribute("data-theme", dark ? "light" : "dark");
    try { localStorage.setItem("theme", dark ? "light" : "dark"); } catch (e) { /* private mode */ }
  });

  try {
    const saved = localStorage.getItem("theme");
    if (saved) document.documentElement.setAttribute("data-theme", saved);
  } catch (e) { /* private mode */ }

  const canvas = el("drawingCanvas");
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
    canvas.addEventListener(name, () => { painting = false; app.end_stroke(); }));

  el("tagInput").addEventListener("keydown", (event) => {
    if (event.key !== "Enter") return;
    event.preventDefault();
    app.add_tag(event.target.value);
    event.target.value = "";
  });

  document.body.setAttribute("data-view", "list");
  loadNotes();
  setInterval(loadNotes, 60000);
}

start().catch((error) => {
  el("connection").textContent = "Workspace failed to load";
  toast("The workspace did not start: " + error.message);
});
