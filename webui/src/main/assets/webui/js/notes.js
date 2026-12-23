const el = (id) => document.getElementById(id);
let notes = [];
let current = null;
let saveTimer = null;
let editorSession = 0;
let saveSeq = 0;
let loadSeq = 0;
let isDirty = false;
let pendingSaves = 0;
// Revisions whose POST failed and could not be queued either, keyed by their
// sequence: they are the ones that only exist in the editor, so the unload
// warning must follow them instead of a single shared flag.
const unpersistedSaves = new Map();
let currentClientKey = null;
let noteEditable = true;
const trashPendingIds = new Set();
const inFlightCreates = new Map();
// Newest snapshot of each note object; older ones still waiting are skipped.
const latestSnapshots = new WeakMap();
const noteColorVersions = new WeakMap();
const lastSaveTasksById = new Map();
const latestSavedSeq = new Map();

function normalizeTags(raw) {
  if (Array.isArray(raw)) {
    return raw.map((t) => String(t).trim()).filter(Boolean);
  }
  if (typeof raw === 'string' && raw.trim()) {
    return raw.split(',').map((t) => t.trim()).filter(Boolean);
  }
  return [];
}

function noteText(note) {
  return typeof note.content === 'string' ? note.content : '';
}

function card(note) {
  const node = document.createElement('article');
  node.className = 'note card';
  node.dataset.id = String(note.id ?? '');
  node.dataset.pinned = note.pinned ? 'true' : 'false';
  node.dataset.archived = note.archived ? 'true' : 'false';
  node.dataset.colorIndex = String(Number.isInteger(note.colorIndex) ? note.colorIndex : 0);
  const tags = normalizeTags(note.tags);
  if (tags.length) node.dataset.tags = tags.join(',');

  const title = document.createElement('h3');
  title.textContent = note.title || 'Untitled';
  const body = document.createElement('p');
  body.textContent = noteText(note);
  node.append(title, body);
  node.addEventListener('click', () => open(note));
  return node;
}

function render() {
  const list = el('noteList');
  if (!list) return;
  list.replaceChildren(...notes.map(card));
  if (el('counter')) el('counter').textContent = notes.length ? String(notes.length) : '';
  if (window.applyNoteFilters) window.applyNoteFilters();
}

function isTrashPending(note = current) {
  return Boolean(note && note.id && String(note.id) !== '0' && trashPendingIds.has(String(note.id)));
}

function hasUnpersistedSaves(noteId) {
  for (const key of unpersistedSaves.values()) {
    if (String(key) === noteId) return true;
  }
  return false;
}

function trackSaveTask(taskKey, task) {
  if (!taskKey) return;
  let tasks = lastSaveTasksById.get(taskKey);
  if (!tasks) {
    tasks = new Set();
    lastSaveTasksById.set(taskKey, tasks);
  }
  tasks.add(task);
  task.finally(() => {
    tasks.delete(task);
    if (tasks.size === 0 && lastSaveTasksById.get(taskKey) === tasks) {
      lastSaveTasksById.delete(taskKey);
    }
  });
}

function updateEditorControls() {
  const pinBtn = el('pinNote');
  const archiveBtn = el('archiveNote');
  const saveBtn = el('saveNote');
  const titleEl = el('title');
  const bodyEl = el('body');
  const deleteBtn = el('deleteNote');
  const colour = el('noteColour');
  const readOnly = !noteEditable || isTrashPending(current);

  if (titleEl) titleEl.readOnly = readOnly;
  if (bodyEl) bodyEl.readOnly = readOnly;
  if (saveBtn) saveBtn.disabled = readOnly;
  if (deleteBtn) deleteBtn.disabled = readOnly || !current || !current.id || String(current.id) === '0';
  if (colour) {
    colour.disabled = readOnly;
    colour.value = String(current && Number.isInteger(current.colorIndex) ? current.colorIndex : 0);
  }
  if (pinBtn) {
    pinBtn.disabled = readOnly || !current || !current.id || String(current.id) === '0';
    pinBtn.textContent = current && current.pinned ? 'Unpin' : 'Pin';
  }
  if (archiveBtn) {
    archiveBtn.disabled = readOnly || !current || !current.id || String(current.id) === '0';
    archiveBtn.textContent = current && current.archived ? 'Unarchive' : 'Archive';
  }
}

function setConnection(state, editable) {
  if (typeof editable === 'boolean') {
    noteEditable = editable;
    window.noteEditable = editable;
    updateEditorControls();
  }
  if (window.setConnectionState) {
    window.setConnectionState(state, editable);
    return;
  }
  const node = el('connection');
  if (!node) return;
  if (state === 'offline') {
    node.textContent = 'Not reachable';
    node.dataset.state = 'offline';
  } else if (editable === false) {
    node.textContent = 'Read only';
    node.dataset.state = 'readonly';
  } else {
    node.textContent = 'Connected';
    node.dataset.state = 'online';
  }
}

function upsertCachedNote(savedId, snapshot, seq) {
  const idStr = String(savedId);
  const prevSeq = latestSavedSeq.get(idStr) || 0;
  if (seq && seq < prevSeq) return;
  if (seq) latestSavedSeq.set(idStr, seq);

  const index = notes.findIndex((item) => String(item.id) === idStr);
  const updated = {
    ...(index >= 0 ? notes[index] : {}),
    id: idStr,
    title: snapshot.title,
    content: snapshot.content,
    colorIndex: snapshot.colorIndex,
    tags: snapshot.tags.join(','),
    pinned: snapshot.pinned,
    archived: typeof snapshot.archived === 'boolean'
      ? snapshot.archived
      : (index >= 0 ? Boolean(notes[index].archived) : false),
    updatedAt: Date.now()
  };

  if (index >= 0) {
    notes[index] = updated;
  } else {
    notes.unshift(updated);
  }
  render();
}

function applySavedNote(reply, payload, noteKey, seq, tab) {
  const savedId = reply && reply.id ? String(reply.id) : (payload.id && payload.id !== '0' ? String(payload.id) : null);
  if (!savedId) return null;
  if (window.retireQueuedEdits) {
    window.retireQueuedEdits(noteKey, seq, savedId, tab);
  }
  upsertCachedNote(savedId, payload, seq);
  if (current && currentClientKey && noteKey && String(currentClientKey) === String(noteKey)) {
    current.id = savedId;
    currentClientKey = savedId;
    updateEditorControls();
  }
  return savedId;
}

async function loadNotes() {
  const seq = ++loadSeq;
  try {
    const response = await fetch('api/notes', {credentials: 'same-origin', cache: 'no-store'});
    if (!response.ok) throw new Error('HTTP ' + response.status);
    const payload = await response.json();
    if (seq !== loadSeq) return;
    notes = Array.isArray(payload.notes) ? payload.notes : [];
    render();
    setConnection('online', Boolean(payload.editable));
    if (window.flushQueue && window.queueSize && window.queueSize() > 0) {
      window.flushQueue().then((sent) => {
        if (sent > 0) loadNotes();
      });
    }
  } catch (error) {
    if (seq !== loadSeq) return;
    setConnection('offline');
  }
}

// Random id for a note that has no server id yet; a retried create reuses it.
function newClientId() {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

const SAVE_TIMEOUT_MS = 10000;

function buildSaveSnapshot() {
  const hasId = current.id !== null && current.id !== undefined && String(current.id) !== '' && String(current.id) !== '0';
  const id = hasId ? String(current.id) : '0';
  const payload = {
    action: 'save',
    id,
    title: el('title').value,
    content: el('body').value,
    colorIndex: Number.isInteger(current.colorIndex) ? current.colorIndex : 0,
    tags: normalizeTags(current.tags),
    pinned: Boolean(current.pinned)
  };
  if (!hasId) payload.clientId = current.clientId || (current.clientId = newClientId());
  return {
    session: editorSession,
    originNote: current,
    noteKey: hasId ? id : currentClientKey,
    colorVersion: noteColorVersions.get(current) || 0,
    seq: 0, // allocated under the queue lock in save()
    payload
  };
}

async function postSave(snapshot) {
  // Bounded so a stalled server cannot hold the queue lock forever; a timed-out
  // save has no status and is queued, and a queued create carries its clientId.
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), SAVE_TIMEOUT_MS);
  try {
    const response = await fetch('api/note', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify(snapshot.payload),
      signal: controller.signal
    });
    // A body that fails on a 2xx (timeout included) is a failed save, not {}.
    const reply = await response.json().catch((error) => {
      if (response.ok) throw error;
      return {};
    });
    if (!response.ok || reply.error) {
      const err = new Error(reply.error || ('HTTP ' + response.status));
      err.status = response.status;
      throw err;
    }
    return reply;
  } finally {
    clearTimeout(timer);
  }
}

function save() {
  if (!current || !noteEditable) return Promise.resolve(null);
  const snapshot = buildSaveSnapshot();
  latestSnapshots.set(snapshot.originNote, snapshot);
  isDirty = false;
  pendingSaves += 1;
  if (el('saved')) el('saved').textContent = 'Saving…';

  const priorCreate = snapshot.payload.id === '0' ? inFlightCreates.get(snapshot.noteKey) : null;

  const task = (async () => {
    // Wait for an in-flight create on the same note so we reuse its server-assigned ID.
    if (priorCreate) {
      const assignedId = await priorCreate.catch(() => null);
      if (assignedId) {
        snapshot.payload.id = assignedId;
      }
    }

    // One lock covers sequence allocation, the POST and the retirement or queueing,
    // so a queue replay or another tab cannot slip in between them.
    const withLock = window.withQueueLock || ((work) => work());
    return withLock(async () => {
      snapshot.seq = window.nextSaveSeq ? window.nextSaveSeq() : ++saveSeq;
      try {
        // A newer snapshot carries the whole note, so sending this one only adds delay.
        if (latestSnapshots.get(snapshot.originNote) !== snapshot) {
          return snapshot.payload.id !== '0' ? snapshot.payload.id : null;
        }
        // Queued creates go first, or a later replay would overwrite this newer edit.
        if (snapshot.payload.id !== '0' && window.replayQueuedCreatesLocked) {
          await window.replayQueuedCreatesLocked();
        }
        const reply = await postSave(snapshot);
        const savedId = applySavedNote(reply, snapshot.payload, snapshot.noteKey, snapshot.seq, window.revisionTab);
        // This revision is persisted; so is every older one for the same note,
        // because a save always writes the whole note from the editor.
        const identity = String(savedId || snapshot.noteKey || '');
        if (savedId && snapshot.noteKey && String(snapshot.noteKey) !== identity) {
          for (const [seq, key] of unpersistedSaves) {
            if (String(key) === String(snapshot.noteKey)) unpersistedSaves.set(seq, identity);
          }
        }
        unpersistedSaves.delete(snapshot.seq);
        for (const [seq, key] of unpersistedSaves) {
          if (String(key) === identity && seq <= snapshot.seq) unpersistedSaves.delete(seq);
        }
        const isLatestColor = (noteColorVersions.get(snapshot.originNote) || 0) === snapshot.colorVersion;
        if (savedId) {
          snapshot.originNote.id = savedId;
          snapshot.originNote.title = snapshot.payload.title;
          snapshot.originNote.content = snapshot.payload.content;
          if (isLatestColor) {
            snapshot.originNote.colorIndex = snapshot.payload.colorIndex;
          }
          snapshot.originNote.tags = snapshot.payload.tags.join(',');
          snapshot.originNote.pinned = snapshot.payload.pinned;
        }
        if (snapshot.session === editorSession) {
          if (savedId && current) {
            current.id = savedId;
            currentClientKey = savedId;
            updateEditorControls();
          }
          if (el('saved') && !isDirty) el('saved').textContent = 'Saved';
        }
        return savedId;
      } catch (error) {
        const offline = !error.status;
        const persistedId = snapshot.payload.id && snapshot.payload.id !== '0' ? String(snapshot.payload.id) : null;
        const queueKey = persistedId || snapshot.noteKey;
        const queued = window.queueEditLocked
          ? Boolean(window.queueEditLocked(snapshot.payload, {noteKey: queueKey, seq: snapshot.seq}))
          : false;
        if (!queued) unpersistedSaves.set(snapshot.seq, queueKey);
        if (snapshot.session === editorSession && el('saved')) {
          if (!queued) {
            el('saved').textContent = 'Not saved (storage unavailable)';
          } else {
            el('saved').textContent = offline ? 'Saved on this device' : 'Not saved';
          }
        }
        return null;
      } finally {
        pendingSaves = Math.max(0, pendingSaves - 1);
      }
    });
  })();

  const taskKey = snapshot.payload.id && snapshot.payload.id !== '0'
    ? String(snapshot.payload.id)
    : String(snapshot.noteKey || '');
  trackSaveTask(taskKey, task);
  if (snapshot.payload.id === '0') {
    inFlightCreates.set(snapshot.noteKey, task);
    task.finally(() => {
      if (inFlightCreates.get(snapshot.noteKey) === task) {
        inFlightCreates.delete(snapshot.noteKey);
      }
    });
  }
  return task;
}

function flushPendingSave() {
  if (saveTimer !== null) {
    clearTimeout(saveTimer);
    saveTimer = null;
    return save();
  } else if (isDirty && current) {
    return save();
  }
  return Promise.resolve(null);
}

async function drainPendingSaves(note) {
  if (saveTimer !== null) {
    clearTimeout(saveTimer);
    saveTimer = null;
    await save();
  } else if (isDirty && current === note) {
    await save();
  }
  const noteId = note && note.id && String(note.id) !== '0' ? String(note.id) : null;
  if (noteId) {
    while (true) {
      const tasks = lastSaveTasksById.get(noteId);
      if (!tasks || tasks.size === 0) break;
      await Promise.all(Array.from(tasks, (task) => task.catch(() => null)));
    }
    return !hasUnpersistedSaves(noteId);
  }
  return true;
}

function open(note) {
  flushPendingSave();
  editorSession += 1;
  current = note;
  const hasId = note.id !== null && note.id !== undefined && String(note.id) !== '' && String(note.id) !== '0';
  currentClientKey = hasId ? String(note.id) : ('new:' + Date.now() + ':' + Math.random().toString(36).slice(2, 8));
  isDirty = false;
  el('title').value = note.title || '';
  el('body').value = noteText(note);
  if (el('saved')) el('saved').textContent = '';
  el('editor').hidden = false;
  updateEditorControls();
  el('title').focus();
}

function closeEditorWithoutSave() {
  clearTimeout(saveTimer);
  saveTimer = null;
  el('editor').hidden = true;
  current = null;
  currentClientKey = null;
  isDirty = false;
}

function closeEditor() {
  flushPendingSave();
  closeEditorWithoutSave();
}

function scheduleSave() {
  if (!noteEditable || !current || isTrashPending(current)) return;
  isDirty = true;
  if (el('saved')) el('saved').textContent = 'Unsaved';
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    saveTimer = null;
    save();
  }, 400);
}

async function runNoteAction(actionPayload) {
  if (!noteEditable) return;
  try {
    const response = await fetch('api/note', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify(actionPayload)
    });
    const reply = await response.json().catch(() => ({}));
    if (!response.ok || reply.error) throw new Error(reply.error || ('HTTP ' + response.status));
    await loadNotes();
    return true;
  } catch (error) {
    if (el('saved')) el('saved').textContent = 'Not saved';
    return false;
  }
}

el('closeEditor').addEventListener('click', closeEditor);
if (el('saveNote')) {
  el('saveNote').addEventListener('click', () => {
    if (isTrashPending(current)) return;
    clearTimeout(saveTimer);
    saveTimer = null;
    save();
  });
}
if (el('pinNote')) {
  el('pinNote').addEventListener('click', async () => {
    if (!current || !current.id || String(current.id) === '0') return;
    const actionNote = current;
    const nextPinned = !actionNote.pinned;
    const ok = await runNoteAction({action: 'pin', id: String(actionNote.id), pinned: nextPinned});
    if (ok) {
      actionNote.pinned = nextPinned;
      // The same note can be closed and reopened while the request is in flight,
      // which starts a new editor session but keeps this object: the controls must
      // still follow the stored state, or the button disagrees with the next click.
      if (current === actionNote) {
        updateEditorControls();
      }
    }
  });
}
if (el('archiveNote')) {
  el('archiveNote').addEventListener('click', async () => {
    if (!current || !current.id || String(current.id) === '0') return;
    const actionSession = editorSession;
    const actionNote = current;
    const nextArchived = !actionNote.archived;
    const action = nextArchived ? 'archive' : 'unarchive';
    const ok = await runNoteAction({action, id: String(actionNote.id)});
    if (ok) {
      actionNote.archived = nextArchived;
      if (current === actionNote) {
        updateEditorControls();
        // Only close the editor this action opened: a reopened session is the
        // user's, not ours to dismiss.
        if (actionSession === editorSession && nextArchived) closeEditor();
      }
    }
  });
}
el('title').addEventListener('input', scheduleSave);
el('body').addEventListener('input', scheduleSave);
if (el('noteColour')) {
  el('noteColour').addEventListener('change', (event) => {
    if (!current || !noteEditable || isTrashPending(current)) return;
    current.colorIndex = Number(event.target.value) || 0;
    noteColorVersions.set(current, (noteColorVersions.get(current) || 0) + 1);
    scheduleSave();
  });
}
if (el('deleteNote')) {
  el('deleteNote').addEventListener('click', async () => {
    if (!current || !current.id || String(current.id) === '0' || !noteEditable) return;
    const note = current;
    const noteId = String(note.id);
    const actionSession = editorSession;
    if (trashPendingIds.has(noteId)) return;
    if (!window.confirm('Move this note to Trash?')) return;
    trashPendingIds.add(noteId);
    updateEditorControls();
    try {
      const drained = await drainPendingSaves(note);
      if (!drained) {
        if (el('saved') && current === note && editorSession === actionSession) {
          el('saved').textContent = 'Not saved (storage unavailable)';
        }
        return;
      }
      if (current !== note || editorSession !== actionSession) return;
      const ok = await runNoteAction({action: 'trash', id: noteId});
      if (ok && current === note && editorSession === actionSession) closeEditorWithoutSave();
    } finally {
      trashPendingIds.delete(noteId);
      if (current && String(current.id) === noteId) updateEditorControls();
    }
  });
}
el('newNoteButton').addEventListener('click', () => open({id: null, title: '', content: '', colorIndex: 0, tags: '', pinned: false, archived: false}));
el('newDrawingButton').addEventListener('click', () => { if (window.openDrawing) window.openDrawing(); });

window.addEventListener('beforeunload', (event) => {
  if (saveTimer !== null || isDirty || pendingSaves > 0 || unpersistedSaves.size > 0) {
    event.preventDefault();
    event.returnValue = '';
  }
});

window.loadNotes = loadNotes;
window.runNoteAction = runNoteAction;
window.openNoteEditor = open;
window.getNotes = () => notes.slice();
window.closeNoteEditor = closeEditor;
window.applySavedNote = applySavedNote;
loadNotes();
