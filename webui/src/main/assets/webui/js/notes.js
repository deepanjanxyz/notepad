const el = (id) => document.getElementById(id);
let notes = [];
let current = null;
let saveTimer = null;
let editorSession = 0;
let saveSeq = 0;
let loadSeq = 0;
let isDirty = false;
let isLoadingFullNote = false;
window._emAudioBlobCache = window._emAudioBlobCache || new Map();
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


const RICH_STYLES_MARKER = '---RICH_STYLES_V1---';
const RICH_STYLES_SEP = '\n' + RICH_STYLES_MARKER + '\n';
const AUDIO_LINE_RE = /^\[AUDIO_V1\]voice\/voice-[0-9]+\.(m4a|webm|ogg|wav)$/;
const CHECKLIST_RE = /^(\s*)(?:-\s*)?\[([ xX])\]\s+(.*)$/;
const MD_LINK_RE = /\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g;
const BARE_URL_RE = /(https?:\/\/[^\s<>()\[\]]+)/g;


function shiftFooterOffsets(footer, lineDelta, charDelta) {
  if (!footer || (!lineDelta && !charDelta)) return footer || '';
  return footer
    .split('\n')
    .map((line) => {
      let m = line.match(/^(H[12]):([0-9]+)$/);
      if (m) {
        const next = Math.max(0, parseInt(m[2], 10) + lineDelta);
        return m[1] + ':' + next;
      }
      m = line.match(/^([BIUS]):([0-9]+),([0-9]+)$/);
      if (m) {
        const s = Math.max(0, parseInt(m[2], 10) + charDelta);
        const e = Math.max(s, parseInt(m[3], 10) + charDelta);
        return e > s ? (m[1] + ':' + s + ',' + e) : '';
      }
      m = line.match(/^L:([0-9]+),([0-9]+):(.+)$/);
      if (m) {
        const s = Math.max(0, parseInt(m[1], 10) + charDelta);
        const e = Math.max(s, parseInt(m[2], 10) + charDelta);
        return e > s ? ('L:' + s + ',' + e + ':' + m[3]) : '';
      }
      return line;
    })
    .filter((line, idx, arr) => line !== '' || idx === 0)
    .join('\n');
}
function shiftFooterBlockLines(footer, delta) {
  return shiftFooterOffsets(footer, delta, 0);
}

function splitRichStyles(raw) {
  if (typeof raw !== 'string') return { body: '', footer: '' };
  const idx = raw.lastIndexOf(RICH_STYLES_SEP);
  if (idx === -1) return { body: raw, footer: '' };
  return {
    body: raw.slice(0, idx),
    footer: raw.slice(idx)
  };
}

function stripAudioLines(text) {
  if (!text || text.indexOf('[AUDIO_V1]') === -1) return text || '';
  return text
    .split('\n')
    .filter((line) => !AUDIO_LINE_RE.test(line.trim()))
    .join('\n')
    .replace(/^\n+/, '');
}

function extractRichLinks(footer, plainBody) {
  const out = [];
  if (!footer) return out;
  const lines = footer.split('\n');
  for (const line of lines) {
    if (!line.startsWith('L:')) continue;
    const parts = line.slice(2).split(':');
    if (parts.length < 2) continue;
    const bounds = parts[0].split(',');
    const start = parseInt(bounds[0], 10);
    const end = parseInt(bounds[1], 10);
    const url = parts.slice(1).join(':').trim();
    if (!/^https?:\/\//i.test(url)) continue;
    const label = (!Number.isNaN(start) && !Number.isNaN(end) && end > start && end <= plainBody.length)
      ? plainBody.slice(start, end).trim()
      : '';
    out.push({ title: label || urlHost(url), url });
  }
  return out;
}

function urlHost(url) {
  try { return new URL(url).hostname.replace(/^www\./, ''); } catch (_) { return url; }
}

function extractLinksFromText(text, footer) {
  const seen = new Set();
  const links = [];
  const add = (title, url) => {
    const cleanUrl = String(url || '').trim();
    if (!cleanUrl || seen.has(cleanUrl)) return;
    seen.add(cleanUrl);
    links.push({ title: (title || '').trim() || urlHost(cleanUrl), url: cleanUrl });
  };
  for (const rl of extractRichLinks(footer, text)) add(rl.title, rl.url);
  MD_LINK_RE.lastIndex = 0;
  let m;
  while ((m = MD_LINK_RE.exec(text)) !== null) {
    add(m[1], m[2]);
  }
  BARE_URL_RE.lastIndex = 0;
  while ((m = BARE_URL_RE.exec(text)) !== null) {
    add('', m[1]);
  }
  return links;
}

function makeTickSvg() {
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', '0 0 16 16');
  svg.setAttribute('aria-hidden', 'true');
  const path = document.createElementNS(ns, 'path');
  path.setAttribute('d', 'M3.5 8.2 6.6 11.2 12.5 4.8');
  path.setAttribute('fill', 'none');
  path.setAttribute('stroke', 'currentColor');
  path.setAttribute('stroke-width', '2');
  path.setAttribute('stroke-linecap', 'round');
  path.setAttribute('stroke-linejoin', 'round');
  svg.appendChild(path);
  return svg;
}

function buildLinkCard(link) {
  const a = document.createElement('a');
  a.className = 'em-link-card';
  a.href = link.url;
  a.target = '_blank';
  a.rel = 'noopener noreferrer';
  a.addEventListener('click', (e) => e.stopPropagation());
  const title = document.createElement('span');
  title.className = 'em-link-title';
  title.textContent = link.title;
  const url = document.createElement('span');
  url.className = 'em-link-url';
  url.textContent = link.url;
  a.append(title, url);
  return a;
}

function formatReminder(ms) {
  const num = Number(ms);
  if (!num || Number.isNaN(num) || num <= 0) return '';
  try {
    return new Date(num).toLocaleString(undefined, {
      month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit'
    });
  } catch (_) {
    return '';
  }
}

function toggleChecklistLineInRaw(rawContent, lineIndex) {
  const { body, footer } = splitRichStyles(rawContent || '');
  const lines = body.split('\n');
  if (lineIndex < 0 || lineIndex >= lines.length) return rawContent;
  const m = lines[lineIndex].match(CHECKLIST_RE);
  if (!m) return rawContent;
  const checked = m[2].toLowerCase() === 'x';
  lines[lineIndex] = m[1] + (checked ? '[ ] ' : '[x] ') + m[3];
  return lines.join('\n') + footer;
}

function extractAudioLines(text) {
  if (!text || text.indexOf('[AUDIO_V1]') === -1) return [];
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => AUDIO_LINE_RE.test(line));
}

async function ensureFullContent(note) {
  if (!note || !note.id || String(note.id) === '0') return note ? (note.content || '') : '';
  if (typeof note.content === 'string') return note.content;
  const res = await fetch('api/note?id=' + encodeURIComponent(String(note.id)), {
    credentials: 'same-origin',
    cache: 'no-store'
  });
  if (!res.ok) throw new Error('HTTP ' + res.status);
  const full = await res.json();
  note.title = typeof full.title === 'string' ? full.title : (note.title || '');
  note.content = typeof full.content === 'string' ? full.content : '';
  if (Number.isInteger(full.colorIndex)) note.colorIndex = full.colorIndex;
  if (typeof full.pinned === 'boolean') note.pinned = full.pinned;
  if (typeof full.archived === 'boolean') note.archived = full.archived;
  if (full.tags !== undefined) note.tags = full.tags;
  return note.content;
}

// Keep saves ordered even when the browser does not support Web Locks.
let saveTail = Promise.resolve();
function serializeSave(work) {
  const task = saveTail.then(() => window.withQueueLock ? window.withQueueLock(work) : work());
  saveTail = task.catch(() => {});
  return task;
}

async function saveNoteDirect(note, newContent, patch) {
  if (typeof newContent === 'string') note.content = newContent;
  if (patch) Object.assign(note, patch);
  if (!el('editor') || el('editor').hidden) render();
  try {
    await serializeSave(async () => {
      const content = await ensureFullContent(note);
      if (patch) Object.assign(note, patch);
      const id = String(note.id);
      const payload = {
        action: 'save', id, title: note.title || '', content,
        colorIndex: Number.isInteger(note.colorIndex) ? note.colorIndex : 0,
        tags: normalizeTags(note.tags), pinned: !!note.pinned
      };
      const seq = window.nextSaveSeq ? window.nextSaveSeq() : ++saveSeq;
      try {
        await postSave({ payload });
      } catch (error) {
        if (!window.queueEditLocked?.(payload, { noteKey: id, seq })) throw error;
        return;
      }
      window.retireQueuedEdits?.(id, seq, id, window.revisionTab);
    });
  } catch (_) {
    window.alert('Could not save the note. Please try again.');
  }
}

function buildAudioPlayButton(audioRef, compact) {
  const wrap = document.createElement('div');
  wrap.className = 'em-audio-player-wrap' + (compact ? ' is-compact' : '');
  const btn = document.createElement('button');
  btn.type = 'button';
  btn.className = 'em-audio-chip em-audio-play-btn';
  btn.textContent = '\u25B6 Play voice note';
  btn.addEventListener('click', async (e) => {
    e.stopPropagation();
    const cached = window._emAudioBlobCache.get(audioRef);
    if (cached) {
      mountAudioTag(wrap, cached);
      return;
    }
    btn.disabled = true;
    btn.textContent = 'Loading audio…';
    try {
      const res = await fetch('api/note', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'get_audio', ref: audioRef })
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok || data.error || !data.base64) {
        throw new Error(data.error || 'Unavailable');
      }
      const bin = atob(data.base64);
      const bytes = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      const blob = new Blob([bytes], { type: data.mime || 'audio/mp4' });
      const url = URL.createObjectURL(blob);
      window._emAudioBlobCache.set(audioRef, url);
      mountAudioTag(wrap, url);
    } catch (err) {
      btn.disabled = false;
      btn.textContent = '\u26A0 ' + (err.message || 'Audio unavailable');
    }
  });
  wrap.appendChild(btn);
  return wrap;
}

function mountAudioTag(wrap, url) {
  const audio = document.createElement('audio');
  audio.className = 'em-audio-player';
  audio.controls = true;
  audio.autoplay = true;
  audio.src = url;
  audio.addEventListener('click', (ev) => ev.stopPropagation());
  wrap.replaceChildren(audio);
}

const CARD_SWATCH_COLORS = [
  '#ffffff', '#f28b82', '#fbbc04', '#fff475', '#ccff90', '#a7ffeb',
  '#d7aefb', '#aecbfa', '#e8b4f8', '#c5cae9', '#fdcfe8', '#cfd8dc'
];

function openCardColorPopover(anchorBtn, note, cardNode) {
  document.querySelectorAll('.em-card-color-popover').forEach((n) => n.remove());
  const pop = document.createElement('div');
  pop.className = 'em-card-color-popover';
  pop.addEventListener('click', (e) => e.stopPropagation());
  CARD_SWATCH_COLORS.forEach((hex, idx) => {
    const sw = document.createElement('button');
    sw.type = 'button';
    sw.className = 'swatch' + ((Number(note.colorIndex) || 0) === idx ? ' is-selected' : '');
    sw.style.background = hex;
    sw.setAttribute('aria-label', 'Color ' + idx);
    sw.addEventListener('click', (e) => {
      e.stopPropagation();
      note.colorIndex = idx;
      cardNode.dataset.colorIndex = String(idx);
      pop.remove();
      saveNoteDirect(note, undefined, { colorIndex: idx });
    });
    pop.appendChild(sw);
  });
  const rect = anchorBtn.getBoundingClientRect();
  pop.style.top = Math.min(rect.bottom + 6, window.innerHeight - 110) + 'px';
  pop.style.left = Math.max(8, Math.min(rect.right - 208, window.innerWidth - 216)) + 'px';
  document.body.appendChild(pop);
  const closePop = (ev) => {
    if (!pop.contains(ev.target) && ev.target !== anchorBtn) {
      pop.remove();
      document.removeEventListener('pointerdown', closePop, true);
    }
  };
  setTimeout(() => document.addEventListener('pointerdown', closePop, true), 0);
}

window.EliteMemoFormat = {
  splitRichStyles,
  stripAudioLines,
  extractAudioLines,
  extractLinksFromText,
  buildLinkCard,
  makeTickSvg,
  formatReminder,
  toggleChecklistLineInRaw,
  buildAudioPlayButton,
  AUDIO_LINE_RE,
  CHECKLIST_RE
};

function card(note) {
  const node = document.createElement('article');
  node.className = 'note card';
  node.dataset.id = String(note.id ?? '');
  node.dataset.pinned = note.pinned ? 'true' : 'false';
  node.dataset.archived = note.archived ? 'true' : 'false';
  node.dataset.colorIndex = String(Number.isInteger(note.colorIndex) ? note.colorIndex : 0);
  const tags = normalizeTags(note.tags);
  if (tags.length) node.dataset.tags = tags.join(',');

  const head = document.createElement('div');
  head.className = 'em-card-head';
  const title = document.createElement('h3');
  title.textContent = note.title || 'Untitled';
  const colorBtn = document.createElement('button');
  colorBtn.type = 'button';
  colorBtn.className = 'em-card-color-btn';
  colorBtn.title = 'Change note color';
  colorBtn.setAttribute('aria-label', 'Change note color');
  const dot = document.createElement('span');
  dot.className = 'em-color-dot';
  dot.dataset.color = String(Number.isInteger(note.colorIndex) ? note.colorIndex : 0);
  colorBtn.appendChild(dot);
  colorBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    openCardColorPopover(colorBtn, note, node);
  });
  head.append(title, colorBtn);
  node.appendChild(head);

  const raw = typeof note.content === 'string' ? note.content : (typeof note.preview === 'string' ? note.preview : '');
  const { body: richBody, footer } = splitRichStyles(raw);
  const cleanBody = stripAudioLines(richBody);
  const lines = cleanBody.split('\n');

  const bodyWrap = document.createElement('div');
  bodyWrap.className = 'em-card-body';

  const hasChecklist = lines.some((l) => CHECKLIST_RE.test(l));
  const plainLines = [];
  let shownLines = 0;

  if (hasChecklist) {
    lines.forEach((line, idx) => {
      if (shownLines >= 8) return;
      const m = line.match(CHECKLIST_RE);
      if (m) {
        const checked = m[2].toLowerCase() === 'x';
        const row = document.createElement('div');
        row.className = 'em-check-row' + (checked ? ' is-checked' : '');
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'em-check-btn' + (checked ? ' is-checked' : '');
        btn.setAttribute('aria-label', checked ? 'Mark unchecked' : 'Mark checked');
        btn.setAttribute('aria-pressed', String(checked));
        if (checked) btn.appendChild(makeTickSvg());
        btn.addEventListener('click', (e) => {
          e.stopPropagation();
          const updated = toggleChecklistLineInRaw(raw, idx + (raw.split('\n').length - lines.length));
          // Recompute exact line index against richBody (ignoring stripped audio lines)
          const rawBodyLines = richBody.split('\n');
          let visibleCount = 0;
          let targetRawIdx = -1;
          for (let r = 0; r < rawBodyLines.length; r++) {
            if (AUDIO_LINE_RE.test(rawBodyLines[r].trim())) continue;
            if (visibleCount === idx) { targetRawIdx = r; break; }
            visibleCount++;
          }
          if (targetRawIdx >= 0) {
            const nextRaw = toggleChecklistLineInRaw(raw, targetRawIdx);
            if (note.id) saveNoteDirect(note, nextRaw);
          } else if (note.id) {
            saveNoteDirect(note, updated);
          }
        });
        const label = document.createElement('span');
        label.className = 'em-check-text';
        label.textContent = m[3];
        row.append(btn, label);
        bodyWrap.appendChild(row);
        shownLines++;
      } else if (line.trim()) {
        const p = document.createElement('p');
        p.className = 'em-card-line';
        p.textContent = line;
        bodyWrap.appendChild(p);
        shownLines++;
      }
    });
  } else {
    for (const line of lines) {
      if (line.trim()) plainLines.push(line);
    }
    if (plainLines.length) {
      const p = document.createElement('p');
      p.textContent = plainLines.join('\n');
      bodyWrap.appendChild(p);
    }
  }
  node.appendChild(bodyWrap);

  const links = extractLinksFromText(cleanBody, footer);
  if (links.length) {
    const linkList = document.createElement('div');
    linkList.className = 'em-link-list';
    links.slice(0, 2).forEach((lnk) => linkList.appendChild(buildLinkCard(lnk)));
    node.appendChild(linkList);
  }

  const audioLines = extractAudioLines(richBody);
  if (audioLines.length) {
    node.appendChild(buildAudioPlayButton(audioLines[0], true));
    if (audioLines.length > 1) {
      const more = document.createElement('div');
      more.className = 'em-audio-more';
      more.textContent = '+' + (audioLines.length - 1) + ' more voice note' + (audioLines.length > 2 ? 's' : '');
      node.appendChild(more);
    }
  }

  const reminderText = formatReminder(note.reminderTime);
  if (reminderText) {
    const pill = document.createElement('div');
    pill.className = 'em-reminder-pill';
    pill.textContent = '\u23F0 ' + reminderText;
    node.appendChild(pill);
  }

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
  if (!el('editor') || el('editor').hidden) {
    render();
  }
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
    content: (function () {
      const visible = el('body').value || '';
      const audio = Array.isArray(window._emCurrentAudioLines) ? window._emCurrentAudioLines : [];
      const positions = Array.isArray(window._emCurrentAudioPositions) ? window._emCurrentAudioPositions : null;
      const baseFooter = window._emCurrentFooter || '';
      if (!audio.length) return visible + baseFooter;
      if (positions && positions.length === audio.length) {
        const lines = visible ? visible.split('\n') : [];
        const pairs = audio.map((line, idx) => ({ line, pos: Math.max(0, Math.min(lines.length, positions[idx])) }));
        pairs.sort((a, b) => b.pos - a.pos);
        for (const pair of pairs) lines.splice(pair.pos, 0, pair.line);
        return lines.join('\n') + baseFooter;
      }
      const audioPrefix = audio.join('\n') + (visible ? '\n' : '');
      return audioPrefix + visible + baseFooter;
    })(),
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
      err.conflict = Boolean(reply.conflict);
      err.noteId = reply.id ? String(reply.id) : null;
      throw err;
    }
    return reply;
  } finally {
    clearTimeout(timer);
  }
}

function save() {
  if (!current || !noteEditable || isLoadingFullNote) return Promise.resolve(null);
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
    return serializeSave(async () => {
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
        if (error.conflict && error.noteId) {
          window.retireQueuedEdits?.(snapshot.noteKey, snapshot.seq, error.noteId, window.revisionTab);
          if (current === snapshot.originNote && current.id === '0') {
            current.id = error.noteId;
            currentClientKey = error.noteId;
          }
          return error.noteId;
        }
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
  const mySession = editorSession;
  current = note;
  const hasId = note.id !== null && note.id !== undefined && String(note.id) !== '' && String(note.id) !== '0';
  currentClientKey = hasId ? String(note.id) : ('new:' + Date.now() + ':' + Math.random().toString(36).slice(2, 8));
  isDirty = false;
  isLoadingFullNote = hasId && typeof note.content !== 'string';

  const applyBodyToEditor = (rawText) => {
    const _split = splitRichStyles(rawText || '');
    const _audio = extractAudioLines(_split.body);
    const _rawLines = (_split.body || '').split('\n');
    const _audioSet = new Set(_audio);
    const _positions = [];
    let _textIdx = 0;
    for (const _ln of _rawLines) {
      if (_audioSet.has(_ln.trim())) {
        _positions.push(_textIdx);
      } else {
        _textIdx++;
      }
    }
    const _cleanBody = stripAudioLines(_split.body);
    window._emCurrentAudioLines = _audio;
    window._emCurrentAudioPositions = _positions;
    window._emCurrentFooter = _split.footer || '';
    el('body').value = _cleanBody;
    if (window._emLoadBlocksFromBody) window._emLoadBlocksFromBody();
  };

  el('title').value = note.title || '';
  const initialRaw = typeof note.content === 'string'
    ? note.content
    : (typeof note.preview === 'string' ? note.preview : '');
  applyBodyToEditor(initialRaw);
  if (el('saved')) el('saved').textContent = isLoadingFullNote ? 'Loading…' : '';
  el('editor').hidden = false;
  el('editor').dataset.colorIndex = String(Number.isInteger(note.colorIndex) ? note.colorIndex : 0);
  updateEditorControls();

  if (hasId) {
    ensureFullContent(note).then((fullContent) => {
      if (mySession !== editorSession || current !== note) return;
      isLoadingFullNote = false;
      if (!isDirty) {
        el('title').value = note.title || '';
        applyBodyToEditor(fullContent);
        el('editor').dataset.colorIndex = String(Number.isInteger(note.colorIndex) ? note.colorIndex : 0);
        updateEditorControls();
        if (el('saved')) el('saved').textContent = '';
      }
    }).catch(() => {
      if (mySession !== editorSession || current !== note) return;
      isLoadingFullNote = false;
      if (el('saved')) el('saved').textContent = '';
    });
  }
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
  render();
}

function scheduleSave() {
  if (!noteEditable || !current || isTrashPending(current) || isLoadingFullNote) return;
  isDirty = true;
  if (el('saved')) el('saved').textContent = 'Unsaved';
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    saveTimer = null;
    save();
  }, 250);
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

document.addEventListener('visibilitychange', () => {
  if (!document.hidden && (!el('editor') || el('editor').hidden)) {
    loadNotes();
  }
});
window.addEventListener('focus', () => {
  if (!el('editor') || el('editor').hidden) {
    loadNotes();
  }
});


/* ---------- Browser Voice Note Recorder ---------- */
(function () {
  let pendingStart = null;
  let mediaRecorder = null;
  let audioStream = null;
  let chunks = [];
  let timerId = null;
  let startedAt = 0;
  let recordingTargetNote = null;

  const bar = () => el('voiceBar');
  const timerEl = () => el('voiceTimer');
  const statusEl = () => el('voiceStatus');
  const saveBtn = () => el('voiceSaveBtn');

  function formatElapsed(ms) {
    const total = Math.max(0, Math.floor(ms / 1000));
    const m = String(Math.floor(total / 60)).padStart(2, '0');
    const s = String(total % 60).padStart(2, '0');
    return m + ':' + s;
  }

  function cleanupStream() {
    if (timerId) { clearInterval(timerId); timerId = null; }
    if (audioStream) {
      audioStream.getTracks().forEach((t) => t.stop());
      audioStream = null;
    }
    mediaRecorder = null;
    chunks = [];
    if (bar()) bar().hidden = true;
    if (saveBtn()) saveBtn().disabled = false;
  }

  function pickMimeType() {
    if (typeof MediaRecorder === 'undefined' || !MediaRecorder.isTypeSupported) return '';
    const candidates = ['audio/mp4;codecs=mp4a.40.2', 'audio/webm;codecs=opus', 'audio/webm', 'audio/mp4'];
    for (const c of candidates) {
      if (MediaRecorder.isTypeSupported(c)) return c;
    }
    return '';
  }

  function blobToBase64(blob) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => {
        const result = String(reader.result || '');
        const comma = result.indexOf(',');
        resolve(comma >= 0 ? result.slice(comma + 1) : result);
      };
      reader.onerror = () => reject(new Error('Could not read audio'));
      reader.readAsDataURL(blob);
    });
  }

  async function startRecording(targetNote) {
    if (pendingStart || mediaRecorder) return;
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      window.alert('Browser microphone recording requires HTTPS and a supported browser.');
      return;
    }
    const request = pendingStart = {};
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (pendingStart !== request) {
        stream.getTracks().forEach(track => track.stop());
        return;
      }
      audioStream = stream;
      recordingTargetNote = targetNote || null;
      chunks = [];
      const mime = pickMimeType();
      const opts = mime ? { mimeType: mime, audioBitsPerSecond: 32000 } : { audioBitsPerSecond: 32000 };
      try {
        mediaRecorder = new MediaRecorder(stream, opts);
      } catch (_) {
        mediaRecorder = new MediaRecorder(stream);
      }
      const recorder = mediaRecorder;
      recorder.ondataavailable = (ev) => {
        if (mediaRecorder === recorder && ev.data && ev.data.size > 0) chunks.push(ev.data);
      };
      recorder.start();
    } catch (_) {
      if (pendingStart === request) {
        cleanupStream();
        window.alert('Could not start microphone recording.');
      }
      return;
    } finally {
      if (pendingStart === request) pendingStart = null;
    }
    startedAt = Date.now();
    if (statusEl()) statusEl().textContent = 'Recording…';
    if (timerEl()) timerEl().textContent = '00:00';
    if (bar()) bar().hidden = false;
    timerId = setInterval(() => {
      if (timerEl()) timerEl().textContent = formatElapsed(Date.now() - startedAt);
    }, 500);
  }

  async function finishAndSave() {
    if (!mediaRecorder || mediaRecorder.state !== 'recording') return;
    const rec = mediaRecorder;
    const target = recordingTargetNote;
    if (saveBtn()) saveBtn().disabled = true;
    if (statusEl()) statusEl().textContent = 'Saving…';

    await new Promise((resolve) => {
      rec.onstop = resolve;
      try { rec.stop(); } catch (_) { resolve(); }
    });

    if (mediaRecorder !== rec) return;
    const blob = new Blob(chunks, { type: rec.mimeType || 'audio/mp4' });
    cleanupStream();
    if (!blob.size) return;

    async function encodeBlobToUniversalWav(inputBlob) {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return { blob: inputBlob, peaks: null };
      const ctx = new AudioCtx();
      try {
        const ab = await inputBlob.arrayBuffer();
        const decoded = await ctx.decodeAudioData(ab.slice(0));
        const duration = decoded.duration || 1;
        // Pick crisp mono PCM sample rate that stays compact for Binder preview
        const maxBytes = 440000;
        const maxSamples = Math.floor((maxBytes - 44) / 2);
        const targetRate = duration <= 13 ? 16000 : (duration <= 19 ? 11025 : 8000);
        const outLen = Math.max(1, Math.floor(duration * targetRate));
        // Keep the complete compressed recording if PCM would exceed the preview limit.
        if (outLen > maxSamples) return { blob: inputBlob, peaks: null };
        const ch0 = decoded.getChannelData(0);
        const ch1 = decoded.numberOfChannels > 1 ? decoded.getChannelData(1) : null;
        const srcRate = decoded.sampleRate;
        const ratio = srcRate / targetRate;
        const samples = new Int16Array(outLen);
        let maxAbs = 0.001;
        const raw = new Float32Array(outLen);
        for (let i = 0; i < outLen; i++) {
          const srcIdx = Math.min(ch0.length - 1, Math.floor(i * ratio));
          const v = ch1 ? (ch0[srcIdx] + ch1[srcIdx]) * 0.5 : ch0[srcIdx];
          raw[i] = v;
          const a = Math.abs(v);
          if (a > maxAbs) maxAbs = a;
        }
        const gain = maxAbs > 0.98 ? (0.98 / maxAbs) : 1;
        for (let i = 0; i < outLen; i++) {
          const s = Math.max(-1, Math.min(1, raw[i] * gain));
          samples[i] = s < 0 ? s * 0x8000 : s * 0x7FFF;
        }
        // Compute 48 normalized waveform peaks (0..100) for Android AudioNoteBlock
        const peakCount = 48;
        const bucket = Math.max(1, Math.floor(outLen / peakCount));
        const peaks = [];
        for (let p = 0; p < peakCount; p++) {
          let peak = 0;
          const start = p * bucket;
          const end = Math.min(outLen, start + bucket);
          for (let j = start; j < end; j++) {
            const a = Math.abs(raw[j]);
            if (a > peak) peak = a;
          }
          peaks.push(Math.round(Math.min(1, peak / maxAbs) * 100));
        }
        // Write standard RIFF/WAVE 16-bit mono PCM header
        const dataBytes = samples.length * 2;
        const buf = new ArrayBuffer(44 + dataBytes);
        const view = new DataView(buf);
        const ws = (off, str) => { for (let i = 0; i < str.length; i++) view.setUint8(off + i, str.charCodeAt(i)); };
        ws(0, 'RIFF');
        view.setUint32(4, 36 + dataBytes, true);
        ws(8, 'WAVE');
        ws(12, 'fmt ');
        view.setUint32(16, 16, true);
        view.setUint16(20, 1, true);
        view.setUint16(22, 1, true);
        view.setUint32(24, targetRate, true);
        view.setUint32(28, targetRate * 2, true);
        view.setUint16(32, 2, true);
        view.setUint16(34, 16, true);
        ws(36, 'data');
        view.setUint32(40, dataBytes, true);
        new Uint8Array(buf, 44).set(new Uint8Array(samples.buffer));
        return { blob: new Blob([buf], { type: 'audio/wav' }), peaks };
      } catch (_) {
        return { blob: inputBlob, peaks: null };
      } finally {
        try { await ctx.close(); } catch (_) {}
      }
    }

    try {
      const converted = await encodeBlobToUniversalWav(blob);
      const uploadBlob = converted.blob;
      const base64 = await blobToBase64(uploadBlob);
      const upload = serializeSave(async () => {
        const snapshot = target && current === target ? buildSaveSnapshot() : null;
        const cachedSnapshot = !snapshot && target ? latestSnapshots.get(target) : null;
        const queuedWaiting = cachedSnapshot && !cachedSnapshot.seq ? cachedSnapshot : null;
        const payload = snapshot?.payload || queuedWaiting?.payload || {
          id: String(target?.id || '0'), title: target?.title || '', content: target?.content || '',
          colorIndex: target?.colorIndex || 0, tags: normalizeTags(target?.tags), pinned: !!target?.pinned
        };
        const seq = window.nextSaveSeq ? window.nextSaveSeq() : ++saveSeq;
        const reply = await postSave({ payload: {
          ...payload, action: 'save_audio', title: payload.title.trim() || 'Voice note',
          audioBase64: base64, audioMime: uploadBlob.type || 'audio/wav',
          peaks: converted.peaks || undefined
        } });
        if (!reply.id || !reply.audioRef) throw new Error('Incomplete upload response');
        if (!target) return;
        const id = String(reply.id);
        const prepend = content => reply.audioRef + (content ? '\n' + content : '');
        target.id = id;
        target.content = reply.content || prepend(payload.content);
        // A save waiting behind this upload already captured its text. Merge the
        // reference before it can POST or queue that snapshot, even after close.
        const waiting = latestSnapshots.get(target);
        if (waiting && !waiting.seq) {
          waiting.payload.id = id;
          waiting.payload.content = prepend(waiting.payload.content);
        }
        if (snapshot) window.retireQueuedEdits?.(snapshot.noteKey, seq, id, window.revisionTab);
        if (current === target) {
          currentClientKey = id;
          window._emCurrentAudioLines = [reply.audioRef, ...(window._emCurrentAudioLines || [])];
          window._emCurrentAudioPositions = [0, ...(window._emCurrentAudioPositions || [])];
          if (window._emLoadBlocksFromBody) window._emLoadBlocksFromBody();
          if (el('saved') && !isDirty && !pendingSaves) el('saved').textContent = 'Saved';
        }
      });
      if (target) trackSaveTask(String(target.id || currentClientKey), upload.catch(() => null));
      await upload;
      await loadNotes();
    } catch (err) {
      window.alert('Could not save voice note: ' + (err.message || 'Unknown error'));
    }
  }

  document.getElementById('newAudioButton')?.addEventListener('click', () => startRecording(null));
  document.getElementById('editorMicBtn')?.addEventListener('click', () => startRecording(current));
  document.getElementById('voiceCancelBtn')?.addEventListener('click', () => {
    pendingStart = null;
    if (mediaRecorder && mediaRecorder.state === 'recording') {
      try { mediaRecorder.stop(); } catch (_) {}
    }
    cleanupStream();
  });
  document.getElementById('voiceSaveBtn')?.addEventListener('click', finishAndSave);
})();
