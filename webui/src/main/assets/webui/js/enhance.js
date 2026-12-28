(function () {
  const $ = (id) => document.getElementById(id);

  /* ---------- status bar ---------- */
  function statusBar() {
    let bar = $('statusBar');
    if (!bar) {
      bar = document.createElement('div');
      bar.id = 'statusBar';
      bar.className = 'statusbar';
      document.body.prepend(bar);
    }
    const paint = (state, text) => {
      bar.dataset.state = state;
      bar.textContent = text;
    };
    paint('connecting', 'Connecting…');
    window.addEventListener('online', () => paint('connecting', 'Reconnecting…'));
    window.addEventListener('offline', () => paint('offline', 'Connection lost'));
    window.setStatusBar = paint;
  }

  /* ---------- drawing screen ---------- */
  function drawing() {
    const overlay = document.createElement('section');
    overlay.className = 'draw';
    overlay.dataset.open = 'false';
    overlay.innerHTML =
      '<div class="draw-bar">' +
        '<button data-act="close" aria-label="Close drawing">Close</button>' +
        '<span class="draw-divider"></span>' +
        '<button data-tool="pen" class="is-active">Pen</button>' +
        '<button data-tool="marker">Marker</button>' +
        '<button data-tool="eraser">Eraser</button>' +
        '<label class="draw-size">Size <input type="range" data-act="size" min="1" max="48" value="4"></label>' +
        '<input type="color" data-act="colour" value="#19202d" aria-label="Brush colour">' +
        '<button data-act="undo" aria-label="Undo">Undo</button>' +
        '<button data-act="redo" aria-label="Redo">Redo</button>' +
        '<span class="draw-spacer"></span>' +
        '<button data-act="clear">Clear</button>' +
        '<button data-act="save" class="draw-save">Save PNG</button>' +
      '</div><canvas></canvas>';
    document.body.appendChild(overlay);

    const canvas = overlay.querySelector('canvas');
    const ctx = canvas.getContext('2d');
    let drawingActive = false;
    let strokeColour = '#19202d';
    let activeTool = 'pen';
    let brushSize = 4;
    const undoStack = [];
    const redoStack = [];
    const rememberCanvas = (stack, other) => {
      if (!canvas.width || !canvas.height) return;
      stack.push(ctx.getImageData(0, 0, canvas.width, canvas.height));
      if (stack.length > 50) stack.shift();
      other.length = 0;
    };

    function resize() {
      const ratio = window.devicePixelRatio || 1;
      const box = canvas.getBoundingClientRect();
      const snapshot = canvas.width ? ctx.getImageData(0, 0, canvas.width, canvas.height) : null;
      canvas.width = Math.max(1, Math.round(box.width * ratio));
      canvas.height = Math.max(1, Math.round(box.height * ratio));
      ctx.scale(ratio, ratio);
      ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      ctx.strokeStyle = strokeColour;
      if (snapshot) ctx.putImageData(snapshot, 0, 0);
    }

    function point(event) {
      const box = canvas.getBoundingClientRect();
      return {x: event.clientX - box.left, y: event.clientY - box.top};
    }

    function width(event) {
      const pressure = event.pressure && event.pressure > 0 ? event.pressure : 0.5;
      return 1.5 + pressure * 4;
    }

    let last = null;

    canvas.addEventListener('pointerdown', (event) => {
      drawingActive = true;
      event.preventDefault();
      try {
        canvas.setPointerCapture(event.pointerId);
      } catch (ignored) {
        // A pointer that is already gone cannot be captured; drawing still works.
      }
      rememberCanvas(undoStack, redoStack);
      last = point(event);
      ctx.lineWidth = brushSize;
      ctx.globalCompositeOperation = activeTool === 'eraser' ? 'destination-out' : 'source-over';
      ctx.globalAlpha = activeTool === 'marker' ? 0.28 : 1;
    });
    canvas.addEventListener('pointermove', (event) => {
      if (!drawingActive || !last) return;
      event.preventDefault();
      // Synthetic and some device events report no coalesced points; fall back to the event itself.
      const coalesced = event.getCoalescedEvents ? event.getCoalescedEvents() : [];
      const samples = coalesced.length ? coalesced : [event];
      ctx.lineWidth = activeTool === 'pen' ? width(event) * brushSize / 4 : brushSize;
      for (const sample of samples) {
        const p = point(sample);
        ctx.beginPath();
        ctx.moveTo(last.x, last.y);
        ctx.lineTo(p.x, p.y);
        ctx.stroke();
        last = p;
      }
    });
    const finishStroke = () => { drawingActive = false; last = null; ctx.globalAlpha = 1; ctx.globalCompositeOperation = 'source-over'; };
    canvas.addEventListener('pointerup', finishStroke);
    canvas.addEventListener('pointercancel', finishStroke);

    overlay.addEventListener('click', (event) => {
      const act = event.target.dataset && event.target.dataset.act;
      if (!act) return;
      if (act === 'close') overlay.dataset.open = 'false';
      if (act === 'clear') {
        if (!window.confirm('Clear the canvas?')) return;
        rememberCanvas(undoStack, redoStack);
        ctx.clearRect(0, 0, canvas.width, canvas.height);
      }
      if (act === 'undo' && undoStack.length) {
        redoStack.push(ctx.getImageData(0, 0, canvas.width, canvas.height));
        ctx.putImageData(undoStack.pop(), 0, 0);
      }
      if (act === 'redo' && redoStack.length) {
        undoStack.push(ctx.getImageData(0, 0, canvas.width, canvas.height));
        ctx.putImageData(redoStack.pop(), 0, 0);
      }
      if (act === 'save') {
        const link = document.createElement('a');
        link.download = 'elite-memo-drawing.png';
        link.href = canvas.toDataURL('image/png');
        link.click();
      }
    });
    overlay.querySelector('[data-act="colour"]').addEventListener('input', (event) => {
      strokeColour = event.target.value;
      ctx.strokeStyle = strokeColour;
    });
    overlay.querySelector('[data-act="size"]').addEventListener('input', (event) => {
      brushSize = Number(event.target.value) || 4;
    });
    overlay.querySelectorAll('[data-tool]').forEach((button) => button.addEventListener('click', () => {
      activeTool = button.dataset.tool;
      overlay.querySelectorAll('[data-tool]').forEach((item) => item.classList.toggle('is-active', item === button));
      canvas.style.cursor = activeTool === 'eraser' ? 'cell' : 'crosshair';
    }));

    ctx.strokeStyle = strokeColour;
    ctx.lineWidth = 2.5;
    window.openDrawing = () => {
      overlay.dataset.open = 'true';
      resize();
    };
    window.addEventListener('resize', () => {
      if (overlay.dataset.open === 'true') resize();
    });
  }

  /* ---------- tags ---------- */
  function tags() {
    const host = document.querySelector('.tags') || (() => {
      const div = document.createElement('div');
      div.className = 'tags';
      const list = $('noteList') || $('workspace');
      if (list && list.parentNode) list.parentNode.insertBefore(div, list);
      else document.body.appendChild(div);
      return div;
    })();
    const COLOURS = ['red', 'teal', 'blue', 'mustard'];
    host.addEventListener('click', (event) => {
      const tag = event.target.closest('.tag');
      if (tag) tag.remove();
    });
    window.addTag = (name, colour) => {
      const tag = document.createElement('span');
      tag.className = 'tag';
      tag.dataset.colour = COLOURS.includes(colour) ? colour : COLOURS[0];
      tag.textContent = name;
      host.appendChild(tag);
      return tag;
    };
  }

  /* ---------- search & filters ---------- */
  let searchQuery = '';
  let activeFilter = 'all';

  function applyNoteFilters() {
    const needle = searchQuery;
    document.querySelectorAll('.note, .card').forEach((node) => {
      const pinned = node.dataset.pinned === 'true';
      const archived = node.dataset.archived === 'true';
      let matchesFilter = true;
      if (activeFilter === 'pinned') matchesFilter = pinned && !archived;
      else if (activeFilter === 'archived') matchesFilter = archived;
      else matchesFilter = !archived;

      const haystack = (node.textContent + ' ' + (node.dataset.tags || '')).toLowerCase();
      const matchesSearch = !needle || haystack.includes(needle);
      node.style.display = matchesFilter && matchesSearch ? '' : 'none';
    });
  }
  window.applyNoteFilters = applyNoteFilters;

  function searchAndFilters() {
    const header = document.querySelector('.titlebar') || document.body.firstElementChild;

    const searchBar = document.createElement('div');
    searchBar.className = 'toolbar';
    searchBar.innerHTML = '<input class="search" type="search" placeholder="Search notes">';
    if (header && header.parentNode) header.parentNode.insertBefore(searchBar, header.nextSibling);
    else document.body.prepend(searchBar);

    const filterRow = document.createElement('div');
    filterRow.className = 'toolbar';
    filterRow.innerHTML =
      '<button type="button" data-filter="all" aria-pressed="true" class="is-active">All</button>' +
      '<button type="button" data-filter="pinned" aria-pressed="false">Pinned</button>' +
      '<button type="button" data-filter="archived" aria-pressed="false">Archived</button>';
    if (searchBar.parentNode) searchBar.parentNode.insertBefore(filterRow, searchBar.nextSibling);

    const input = searchBar.querySelector('input');
    input.addEventListener('input', () => {
      searchQuery = input.value.trim().toLowerCase();
      applyNoteFilters();
    });

    filterRow.addEventListener('click', (event) => {
      const btn = event.target.closest('[data-filter]');
      if (!btn) return;
      activeFilter = btn.dataset.filter;
      filterRow.querySelectorAll('[data-filter]').forEach((node) => {
        const selected = node === btn;
        node.classList.toggle('is-active', selected);
        node.setAttribute('aria-pressed', selected ? 'true' : 'false');
      });
      applyNoteFilters();
    });

    applyNoteFilters();
  }

  /* ---------- long press menu & drag reorder ---------- */
  function dragAndDrop() {
    let dragged = null;
    let pendingCard = null;
    let pendingPointerType = '';
    let timer = null;
    let suppressClick = false;
    let startX = 0;
    let startY = 0;
    let longPressed = false;
    const cards = () => document.querySelectorAll('.note, .card');

    function openContextMenu(card, x, y) {
      document.querySelector('.note-context-menu')?.remove();
      const menu = document.createElement('div');
      menu.className = 'menu note-context-menu is-visible';
      menu.setAttribute('role', 'menu');
      menu.style.left = Math.min(x, window.innerWidth - 190) + 'px';
      menu.style.top = Math.min(y, window.innerHeight - 220) + 'px';
      const actions = [
        [card.dataset.pinned === 'true' ? 'Unpin' : 'Pin', async () => {
          const ok = await window.runNoteAction?.({action: 'pin', id: card.dataset.id, pinned: card.dataset.pinned !== 'true'});
          if (ok) window.loadNotes?.();
        }],
        [card.dataset.archived === 'true' ? 'Unarchive' : 'Archive', async () => {
          const ok = await window.runNoteAction?.({action: card.dataset.archived === 'true' ? 'unarchive' : 'archive', id: card.dataset.id});
          if (ok) window.loadNotes?.();
        }],
        ['Change colour', () => {
          const note = (window.getNotes?.() || []).find((item) => String(item.id) === card.dataset.id);
          if (note) {
            document.querySelector('.note-context-menu')?.remove();
            window.openNoteEditor?.(note);
            document.getElementById('noteColour')?.focus();
          }
        }],
        ['Move to Trash', async () => {
          if (!window.confirm('Move this note to Trash?')) return;
          const ok = await window.runNoteAction?.({action: 'trash', id: card.dataset.id});
          if (ok) window.loadNotes?.();
        }]
      ];
      actions.forEach(([label, run]) => {
        const button = document.createElement('button');
        button.type = 'button';
        button.setAttribute('role', 'menuitem');
        button.textContent = label;
        button.addEventListener('click', async () => {
          menu.remove();
          await run();
        });
        menu.appendChild(button);
      });
      document.body.appendChild(menu);
      const close = (event) => {
        if (!menu.contains(event.target)) {
          menu.remove();
          document.removeEventListener('pointerdown', close, true);
        }
      };
      setTimeout(() => document.addEventListener('pointerdown', close, true), 0);
    }

    document.addEventListener('pointerdown', (event) => {
      suppressClick = false;
      if (event.button && event.button !== 0) return;
      if (event.target.closest('button, a, input, select, textarea, .note-context-menu')) return;
      const card = event.target.closest('.note, .card');
      if (!card) return;
      pendingCard = card;
      pendingPointerType = event.pointerType || '';
      startX = event.clientX;
      startY = event.clientY;
      timer = setTimeout(() => {
        pendingCard = null;
        longPressed = true;
        suppressClick = true;
        openContextMenu(card, event.clientX, event.clientY);
      }, 520);
    });
    document.addEventListener('pointerup', (event) => {
      clearTimeout(timer);
      timer = null;
      pendingCard = null;
      if (dragged) {
        const target = document.elementFromPoint(event.clientX, event.clientY)
          ?.closest('.note, .card');
        if (target && target !== dragged && target.parentNode === dragged.parentNode) {
          target.parentNode.insertBefore(dragged, target);
        }
        dragged.dataset.dragging = 'false';
        suppressClick = true;
      }
      document.querySelectorAll('[data-drop]').forEach((n) => n.dataset.drop = 'false');
      dragged = null;
      longPressed = false;
    });
    document.addEventListener('pointercancel', () => {
      clearTimeout(timer);
      timer = null;
      pendingCard = null;
      if (dragged) dragged.dataset.dragging = 'false';
      document.querySelectorAll('[data-drop]').forEach((n) => n.dataset.drop = 'false');
      dragged = null;
      longPressed = false;
    });
    document.addEventListener('pointermove', (event) => {
      if (!dragged) {
        if (pendingCard && Math.hypot(event.clientX - startX, event.clientY - startY) > 8) {
          clearTimeout(timer);
          timer = null;
          if (pendingPointerType !== 'touch') {
            dragged = pendingCard;
            dragged.dataset.dragging = 'true';
          }
          pendingCard = null;
        }
        if (!dragged) return;
      }
      const over = document.elementFromPoint(event.clientX, event.clientY);
      const target = over && over.closest('.note, .card');
      cards().forEach((n) => n.dataset.drop = 'false');
      if (target && target !== dragged) target.dataset.drop = 'true';
    });
    document.addEventListener('click', (event) => {
      if (longPressed) {
        event.preventDefault();
        event.stopImmediatePropagation();
        longPressed = false;
        return;
      }
      if (!suppressClick) return;
      suppressClick = false;
      event.preventDefault();
      event.stopImmediatePropagation();
    }, true);
  }

  /* ---------- download a note ---------- */
  function download() {
    document.addEventListener('click', (event) => {
      const button = event.target.closest('[data-download]');
      if (!button) return;
      const card = button.closest('.note, .card');
      if (!card) return;
      const title = card.querySelector('h3')?.textContent || 'Untitled';
      const body = card.querySelector('p')?.textContent || '';
      const blob = new Blob([title + '\n\n' + body], {type: 'text/plain'});
      const link = document.createElement('a');
      link.download = 'note.txt';
      link.href = URL.createObjectURL(blob);
      link.click();
      URL.revokeObjectURL(link.href);
    });
  }

  /* ---------- offline queue ---------- */
  function queue() {
    const KEY = 'elite-memo-queue';
    const SEQ_KEY = 'elite-memo-seq';
    let flushing = false;
    let retryTimer = null;
    const TAB_ID = Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 8);
    window.revisionTab = TAB_ID;
    // Total order over revisions: sequence first, then the tab that allocated it.
    const isNotNewer = (item, seq, tab) => {
      const itemSeq = item.seq || 0;
      if (itemSeq !== seq) return itemSeq < seq;
      return String(item.tab || '') <= String(tab || '');
    };

    const read = () => {
      try {
        const parsed = JSON.parse(localStorage.getItem(KEY) || '[]');
        return Array.isArray(parsed) ? parsed : [];
      } catch (e) {
        return [];
      }
    };
    const write = (items) => {
      try {
        localStorage.setItem(KEY, JSON.stringify(items));
        return true;
      } catch (e) {
        return false;
      }
    };

    const initialMaxSeq = () => {
      let max = 0;
      try {
        const stored = Number(localStorage.getItem(SEQ_KEY) || '0');
        if (Number.isFinite(stored) && stored > max) max = stored;
      } catch (e) {
        // Ignore unavailable storage; fall back to in-memory sequence.
      }
      for (const item of read()) {
        if (typeof item.seq === 'number' && item.seq > max) max = item.seq;
      }
      return max;
    };

    let localSeq = initialMaxSeq();

    function nextSaveSeq() {
      // Another tab may have written a higher counter since this one loaded, so
      // re-read the shared value before allocating: a sequence lower than one
      // already queued elsewhere would let a stale revision win the last write.
      try {
        const stored = Number(localStorage.getItem(SEQ_KEY) || '0');
        if (Number.isFinite(stored) && stored > localSeq) localSeq = stored;
      } catch (e) {
        // Storage unavailable: keep the in-memory counter.
      }
      localSeq += 1;
      try {
        localStorage.setItem(SEQ_KEY, String(localSeq));
      } catch (e) {
        // Keep advancing in memory even when storage cannot persist the counter.
      }
      return localSeq;
    }
    window.nextSaveSeq = nextSaveSeq;

    function scheduleRetry() {
      if (retryTimer !== null) return;
      retryTimer = setTimeout(() => {
        retryTimer = null;
        if (read().length > 0) flush();
      }, 15000);
    }

    function clearRetry() {
      if (retryTimer !== null) {
        clearTimeout(retryTimer);
        retryTimer = null;
      }
    }

    function queueEditLocked(edit, meta) {
      const items = read();
      const noteKey = meta && meta.noteKey ? String(meta.noteKey) : (edit && edit.id ? String(edit.id) : null);
      const seq = meta && typeof meta.seq === 'number' ? meta.seq : nextSaveSeq();
      if (seq > localSeq) {
        localSeq = seq;
        try { localStorage.setItem(SEQ_KEY, String(localSeq)); } catch (e) {}
      }
      const queueId = Date.now().toString(36) + '-' + nextSaveSeq().toString(36) + '-' + Math.random().toString(36).slice(2, 6);
      const entry = {queueId, noteKey, seq, tab: TAB_ID, payload: edit};

      // Coalesce superseded snapshots for the same note so stale edits cannot replay.
      const filtered = noteKey
        ? items.filter((item) => item.noteKey !== noteKey || !isNotNewer(item, seq, TAB_ID))
        : items;
      filtered.push(entry);
      if (!write(filtered)) return false;
      scheduleRetry();
      return true;
    }

    // Callers must already hold the queue lock (withQueueLock).
    window.queueEditLocked = queueEditLocked;
    // For a save that already holds the lock.
    window.replayQueuedCreatesLocked = async () => {
      if (read().some((item) => item.payload && item.payload.id === '0')) await flushLocked();
    };

    window.retireQueuedEdits = (noteKey, maxSeq, serverId, maxTab) => {
      if (!noteKey) return;
      const keyStr = String(noteKey);
      const items = read();
      let changed = false;
      const next = [];
      for (const item of items) {
        if (item.noteKey === keyStr) {
          if (isNotNewer(item, maxSeq, maxTab)) {
            changed = true;
            continue;
          }
          if (serverId && item.payload && (!item.payload.id || item.payload.id === '0')) {
            next.push({
              ...item,
              noteKey: String(serverId),
              payload: {...item.payload, id: String(serverId)}
            });
            changed = true;
            continue;
          }
        }
        next.push(item);
      }
      if (changed) write(next);
      if (next.length === 0) clearRetry();
    };

    window.queueSize = () => read().length;

    async function withQueueLock(task) {
      if (navigator.locks && typeof navigator.locks.request === 'function') {
        return navigator.locks.request('elite-memo-queue', task);
      }
      return task();
    }

    async function flush() {
      if (flushing) return 0;
      flushing = true;
      try {
        return await withQueueLock(flushLocked);
      } finally {
        flushing = false;
      }
    }

    async function flushLocked() {
      const snapshot = read();
      if (!snapshot.length) {
        clearRetry();
        return 0;
      }
      const processedIds = new Set();
      const reassignedIds = new Map();
      let sentCount = 0;

      for (const queued of snapshot) {
        // A save can retire or update an entry while a previous POST is pending.
        const entry = queued.queueId
          ? read().find((item) => item.queueId === queued.queueId)
          : queued;
        if (!entry) continue;
        const rawPayload = entry.payload || entry;
        const payload = {...rawPayload};
        const mappedId = entry.noteKey ? reassignedIds.get(entry.noteKey) : null;
        if (mappedId && (!payload.id || payload.id === '0')) {
          payload.id = mappedId;
        }
        try {
          const controller = new AbortController();
          const timer = setTimeout(() => controller.abort(), 10000);
          let reply;
          try {
            const response = await fetch('api/note', {
              method: 'POST',
              credentials: 'same-origin',
              headers: {'Content-Type': 'application/json'},
              body: JSON.stringify(payload),
              signal: controller.signal
            });
            if (!response.ok) continue;
            reply = await response.json();
          } finally {
            clearTimeout(timer);
          }
          if (reply.error) {
            if (reply.conflict && reply.id) {
              processedIds.add(entry.queueId);
              if (entry.noteKey) reassignedIds.set(entry.noteKey, String(reply.id));
            }
            continue;
          }
          processedIds.add(entry.queueId);
          sentCount += 1;
          const serverId = reply && reply.id ? String(reply.id) : null;
          if (serverId && entry.noteKey) {
            reassignedIds.set(entry.noteKey, serverId);
          }
          if (window.applySavedNote) {
            window.applySavedNote(reply, payload, entry.noteKey, entry.seq || 0, entry.tab || '');
          }
        } catch (error) {
          break;
        }
      }

      // Reconcile against the live queue so edits appended mid-flush are preserved.
      const current = read();
      const remaining = [];
      for (const item of current) {
        if (item.queueId && processedIds.has(item.queueId)) continue;
        const mappedId = item.noteKey ? reassignedIds.get(item.noteKey) : null;
        if (mappedId && item.payload && (!item.payload.id || item.payload.id === '0')) {
          remaining.push({
            ...item,
            noteKey: mappedId,
            payload: {...item.payload, id: mappedId}
          });
        } else {
          remaining.push(item);
        }
      }
      write(remaining);
      if (remaining.length > 0) scheduleRetry();
      else clearRetry();
      return sentCount;
    }

    window.flushQueue = flush;
    window.withQueueLock = withQueueLock;
    window.addEventListener('online', () => { flush(); });
    if (read().length > 0) scheduleRetry();
  }

  statusBar();
  drawing();
  tags();
  searchAndFilters();
  dragAndDrop();
  download();
  queue();
})();

// Keyboard shortcuts and checksummed JSON export.
(function () {
  const isTyping = (node) => node && (/^(INPUT|TEXTAREA)$/.test(node.tagName) || node.isContentEditable || (node.closest && Boolean(node.closest('[contenteditable="true"]'))));

  document.addEventListener('keydown', (event) => {
    if (isTyping(document.activeElement) || event.metaKey || event.ctrlKey) return;
    const key = event.key.toLowerCase();
    if (key === 'n') { const b = document.getElementById('newNoteButton'); if (b) b.click(); }
    if (key === 'd') { if (window.openDrawing) window.openDrawing(); }
    if (key === '/') {
      const search = document.querySelector('.search');
      if (search) { event.preventDefault(); search.focus(); }
    }
    if (key === 'escape') {
      const draw = document.querySelector('.draw[data-open="true"]');
      if (draw) draw.dataset.open = 'false';
      const editor = document.getElementById('editor');
      if (editor && !editor.hidden) {
        if (window.closeNoteEditor) window.closeNoteEditor();
        else editor.hidden = true;
      }
    }
  });

  async function sha256(text) {
    const bytes = new TextEncoder().encode(text);
    const digest = await crypto.subtle.digest('SHA-256', bytes);
    return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
  }

  window.exportNotes = async () => {
    const data = window.getNotes ? window.getNotes() : [];
    const serialized = JSON.stringify(data);
    const checksum = await sha256(serialized);
    const blob = new Blob([JSON.stringify({checksum, notes: data}, null, 2)], {type: 'application/json'});
    const link = document.createElement('a');
    link.download = 'elite-memo-export.json';
    link.href = URL.createObjectURL(blob);
    link.click();
    URL.revokeObjectURL(link.href);
    return checksum;
  };
})();

// Desktop zoom guard: prevent ctrl+wheel and pinch-to-zoom from shifting the canvas.
(function () {
  window.addEventListener('wheel', (event) => {
    if (event.ctrlKey) event.preventDefault();
  }, {passive: false});

  document.addEventListener('gesturestart', (event) => event.preventDefault());
  document.addEventListener('gesturechange', (event) => event.preventDefault());
  document.addEventListener('gestureend', (event) => event.preventDefault());

  let lastTouch = 0;
  document.addEventListener('touchend', (event) => {
    if (!event.target.closest || !event.target.closest('.draw canvas')) return;
    const now = Date.now();
    if (now - lastTouch < 300 && event.touches.length === 0) event.preventDefault();
    lastTouch = now;
  }, {passive: false});
})();
