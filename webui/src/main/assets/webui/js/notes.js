// The list and the editor talk to the phone directly: no generated module, no glue file.
const el = (id) => document.getElementById(id);
let notes = [];
let current = null;
let saveTimer = null;

function card(note) {
  const node = document.createElement('article');
  node.className = 'note card';
  node.dataset.id = note.id;
  const title = document.createElement('h3');
  title.textContent = note.title || 'Untitled';
  const body = document.createElement('p');
  body.textContent = note.body || '';
  node.append(title, body);
  node.addEventListener('click', () => open(note));
  return node;
}

function render() {
  const list = el('noteList');
  if (!list) return;
  list.replaceChildren(...notes.map(card));
  if (el('counter')) el('counter').textContent = notes.length ? String(notes.length) : '';
}

async function loadNotes() {
  try {
    const response = await fetch('api/notes', {credentials: 'same-origin', cache: 'no-store'});
    if (!response.ok) throw new Error('HTTP ' + response.status);
    const payload = await response.json();
    notes = payload.notes || [];
    render();
    if (el('connection')) {
      el('connection').textContent = payload.editable ? 'Connected' : 'Read only';
      el('connection').dataset.state = payload.editable ? 'online' : 'readonly';
    }
  } catch (error) {
    if (el('connection')) {
      el('connection').textContent = 'Not reachable';
      el('connection').dataset.state = 'offline';
    }
  }
}

function open(note) {
  current = note;
  el('title').value = note.title || '';
  el('body').value = note.body || '';
  el('editor').hidden = false;
  el('title').focus();
}

function save() {
  if (!current) return;
  const payload = {id: current.id, title: el('title').value, body: el('body').value};
  el('saved').textContent = 'Saving…';
  fetch('api/note', {
    method: 'POST',
    credentials: 'same-origin',
    headers: {'Content-Type': 'application/json'},
    body: JSON.stringify(payload)
  }).then((response) => {
    el('saved').textContent = response.ok ? 'Saved' : 'Not saved';
    if (!response.ok && window.queueEdit) window.queueEdit(payload);
  }).catch(() => {
    el('saved').textContent = 'Saved on this device';
    if (window.queueEdit) window.queueEdit(payload);
  });
}

function scheduleSave() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    saveTimer = null;
    save();
  }, 400);
}

el('closeEditor').addEventListener('click', () => {
  if (saveTimer !== null) {
    clearTimeout(saveTimer);
    saveTimer = null;
    save();
  }
  el('editor').hidden = true;
  current = null;
});
el('title').addEventListener('input', scheduleSave);
el('body').addEventListener('input', scheduleSave);
el('newNoteButton').addEventListener('click', () => open({id: null, title: '', body: ''}));
el('newDrawingButton').addEventListener('click', () => { if (window.openDrawing) window.openDrawing(); });

window.loadNotes = loadNotes;
loadNotes();
