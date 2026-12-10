import init, { WebApp } from "../pkg/elite_memo_web.js";

const app = new WebApp();
const listEl = document.getElementById("noteList");
const searchEl = document.getElementById("search");
const counterEl = document.getElementById("counter");
const statusEl = document.getElementById("connection");
const titleEl = document.getElementById("noteTitle");
const bodyEl = document.getElementById("noteBody");
const canvasEl = document.getElementById("drawingCanvas");
const surfaceEl = document.getElementById("drawingSurface");
const tagInput = document.getElementById("tagInput");
const toastEl = document.getElementById("toast");

let searchTimer = 0;

function toast(message) {
  toastEl.textContent = message;
  toastEl.hidden = false;
  clearTimeout(toastEl._timer);
  toastEl._timer = setTimeout(() => { toastEl.hidden = true; }, 2200);
}

function drawList() {
  listEl.innerHTML = app.render_list();
  counterEl.textContent = String(listEl.children.length) + " notes";
}

function loadNotes() {
  return fetch("api/notes", { credentials: "same-origin", cache: "no-store" })
    .then((response) => response.ok ? response.json() : Promise.reject(response.status))
    .then((payload) => {
      app.set_notes(JSON.stringify(payload.notes || []));
      statusEl.textContent = payload.editable ? "Connected" : "Read only";
      drawList();
    })
    .catch(() => { statusEl.textContent = "Not reachable"; });
}

function openNote(id) {
  const drawing = app.open(id);
  document.body.setAttribute("data-view", "note");
  document.getElementById("note").hidden = false;
  document.getElementById("placeholder").hidden = true;
  bodyEl.hidden = drawing;
  surfaceEl.hidden = !drawing;
  if (drawing) {
    app.paint(canvasEl);
  } else {
    bodyEl.value = "";
    fetch("api/note?id=" + encodeURIComponent(id), { credentials: "same-origin" })
      .then((response) => response.json())
      .then((note) => { bodyEl.value = note.content || ""; titleEl.value = note.title || ""; });
  }
  drawList();
}

function save() {
  const payload = app.save_payload(titleEl.value, bodyEl.value);
  fetch("api/note", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: payload,
    credentials: "same-origin"
  }).then((response) => response.json().then((body) => {
    if (!response.ok || body.error) throw new Error(body.error || "rejected");
    toast("Saved.");
    return loadNotes();
  })).catch((error) => toast(error.message || "Could not save."));
}

listEl.addEventListener("click", (event) => {
  const row = event.target.closest(".note-row");
  if (row) openNote(row.dataset.id);
});

searchEl.addEventListener("input", () => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => { app.set_query(searchEl.value); drawList(); }, 120);
});

document.getElementById("sortSelect").addEventListener("change", (event) => {
  app.set_sort(event.target.value);
  drawList();
});

document.querySelectorAll(".chip").forEach((chip) => {
  chip.addEventListener("click", () => {
    document.querySelectorAll(".chip").forEach((other) => other.classList.toggle("is-active", other === chip));
    app.set_filter(chip.dataset.filter);
    drawList();
  });
});

document.getElementById("newNoteButton").addEventListener("click", () => {
  app.start_note();
  document.getElementById("note").hidden = false;
  document.getElementById("placeholder").hidden = true;
  bodyEl.hidden = false;
  surfaceEl.hidden = true;
  titleEl.value = "";
  bodyEl.value = "";
  document.body.setAttribute("data-view", "note");
});

document.getElementById("newDrawingButton").addEventListener("click", () => {
  app.start_drawing();
  document.getElementById("note").hidden = false;
  document.getElementById("placeholder").hidden = true;
  bodyEl.hidden = true;
  surfaceEl.hidden = false;
  titleEl.value = "";
  app.paint(canvasEl);
  document.body.setAttribute("data-view", "note");
});

document.getElementById("saveButton").addEventListener("click", save);

tagInput.addEventListener("keydown", (event) => {
  if (event.key !== "Enter") return;
  event.preventDefault();
  app.add_tag(tagInput.value);
  tagInput.value = "";
});

let drawing = false;
canvasEl.addEventListener("pointerdown", (event) => {
  const box = canvasEl.getBoundingClientRect();
  drawing = true;
  canvasEl.setPointerCapture(event.pointerId);
  app.begin_stroke(
    (event.clientX - box.left) * (canvasEl.width / box.width),
    (event.clientY - box.top) * (canvasEl.height / box.height)
  );
});
canvasEl.addEventListener("pointermove", (event) => {
  if (!drawing) return;
  const box = canvasEl.getBoundingClientRect();
  app.extend_stroke(
    (event.clientX - box.left) * (canvasEl.width / box.width),
    (event.clientY - box.top) * (canvasEl.height / box.height)
  );
  app.paint(canvasEl);
});
["pointerup", "pointercancel"].forEach((name) => canvasEl.addEventListener(name, () => {
  drawing = false;
  app.end_stroke();
}));

init().then(loadNotes);
