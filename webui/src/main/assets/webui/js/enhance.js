// Additive behaviour for the browser view: a status bar that reacts the moment the
// socket drops, a drawing screen behind the + button, tags, search, drag to reorder,
// note download and an offline queue for edits made while the phone is away.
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
        '<button data-act="close">Close</button>' +
        '<button data-act="save">Save PNG</button>' +
        '<button data-act="clear">Clear</button>' +
        '<input type="color" data-act="colour" value="#16181d">' +
      '</div><canvas></canvas>';
    document.body.appendChild(overlay);

    const canvas = overlay.querySelector('canvas');
    const ctx = canvas.getContext('2d');
    let drawing = false;

    function resize() {
      const ratio = window.devicePixelRatio || 1;
      const box = canvas.getBoundingClientRect();
      const snapshot = canvas.width ? ctx.getImageData(0, 0, canvas.width, canvas.height) : null;
      canvas.width = Math.max(1, Math.round(box.width * ratio));
      canvas.height = Math.max(1, Math.round(box.height * ratio));
      ctx.scale(ratio, ratio);
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      if (snapshot) ctx.putImageData(snapshot, 0, 0);
    }

    function point(event) {
      const box = canvas.getBoundingClientRect();
      return {x: event.clientX - box.left, y: event.clientY - box.top};
    }

    function width(event) {
      // A stylus reports pressure; a finger does not, so keep the default width there.
      const pressure = event.pressure && event.pressure > 0 ? event.pressure : 0.5;
      return 1.5 + pressure * 4;
    }

    let last = null;

    canvas.addEventListener('pointerdown', (event) => {
      drawing = true;
      event.preventDefault();
      try {
        canvas.setPointerCapture(event.pointerId);
      } catch (ignored) {
        // A pointer that is already gone cannot be captured; drawing still works.
      }
      last = point(event);
      ctx.lineWidth = width(event);
    });
    canvas.addEventListener('pointermove', (event) => {
      if (!drawing || !last) return;
      event.preventDefault();
      // Each segment is its own path, so a resize that clears the canvas cannot
      // leave the stroke without a starting point.
      // Synthetic and some device events report no coalesced points, so fall back
      // to the event itself rather than drawing nothing.
      const coalesced = event.getCoalescedEvents ? event.getCoalescedEvents() : [];
      const samples = coalesced.length ? coalesced : [event];
      ctx.lineWidth = width(event);
      for (const sample of samples) {
        const p = point(sample);
        ctx.beginPath();
        ctx.moveTo(last.x, last.y);
        ctx.lineTo(p.x, p.y);
        ctx.stroke();
        last = p;
      }
    });
    canvas.addEventListener('pointerup', () => { drawing = false; last = null; });
    canvas.addEventListener('pointercancel', () => { drawing = false; last = null; });

    overlay.addEventListener('click', (event) => {
      const act = event.target.dataset && event.target.dataset.act;
      if (!act) return;
      if (act === 'close') overlay.dataset.open = 'false';
      if (act === 'clear') ctx.clearRect(0, 0, canvas.width, canvas.height);
      if (act === 'save') {
        const link = document.createElement('a');
        link.download = 'elite-memo-drawing.png';
        link.href = canvas.toDataURL('image/png');
        link.click();
      }
    });
    overlay.querySelector('[data-act="colour"]').addEventListener('input', (event) => {
      ctx.strokeStyle = event.target.value;
    });

    ctx.strokeStyle = '#16181d';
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

  /* ---------- search ---------- */
  function search() {
    const bar = document.createElement('div');
    bar.className = 'toolbar';
    bar.innerHTML = '<input class="search" type="search" placeholder="Search notes">';
    const header = document.querySelector('.titlebar') || document.body.firstElementChild;
    if (header && header.parentNode) header.parentNode.insertBefore(bar, header.nextSibling);
    else document.body.prepend(bar);

    const input = bar.querySelector('input');
    input.addEventListener('input', () => {
      const needle = input.value.trim().toLowerCase();
      document.querySelectorAll('.note, .card, li').forEach((node) => {
        const text = node.textContent.toLowerCase();
        node.style.display = !needle || text.includes(needle) ? '' : 'none';
      });
    });
  }

  /* ---------- long press drag ---------- */
  function dragAndDrop() {
    let dragged = null;
    let timer = null;
    let suppressClick = false;
    const cards = () => document.querySelectorAll('.note, .card');

    document.addEventListener('pointerdown', (event) => {
      suppressClick = false;
      const card = event.target.closest('.note, .card');
      if (!card) return;
      timer = setTimeout(() => {
        dragged = card;
        card.dataset.dragging = 'true';
      }, 350);
    });
    document.addEventListener('pointerup', (event) => {
      clearTimeout(timer);
      if (dragged) {
        const target = document.elementFromPoint(event.clientX, event.clientY)
          ?.closest('.note, .card');
        if (target && target !== dragged) target.parentNode.insertBefore(dragged, target);
        dragged.dataset.dragging = 'false';
        suppressClick = true;
      }
      document.querySelectorAll('[data-drop]').forEach((n) => n.dataset.drop = 'false');
      dragged = null;
    });
    document.addEventListener('pointercancel', () => {
      clearTimeout(timer);
      if (dragged) dragged.dataset.dragging = 'false';
      document.querySelectorAll('[data-drop]').forEach((n) => n.dataset.drop = 'false');
      dragged = null;
    });
    document.addEventListener('pointermove', (event) => {
      if (!dragged) return;
      const over = document.elementFromPoint(event.clientX, event.clientY);
      const target = over && over.closest('.note, .card');
      cards().forEach((n) => n.dataset.drop = 'false');
      if (target && target !== dragged) target.dataset.drop = 'true';
    });
    document.addEventListener('click', (event) => {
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
      const blob = new Blob([card.textContent], {type: 'text/plain'});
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
    const read = () => { try { return JSON.parse(localStorage.getItem(KEY) || '[]'); } catch (e) { return []; } };
    const write = (items) => localStorage.setItem(KEY, JSON.stringify(items));

    window.queueEdit = (edit) => {
      const items = read();
      items.push(edit);
      write(items);
      return items.length;
    };
    window.queueSize = () => read().length;

    async function flush() {
      const items = read();
      if (!items.length) return 0;
      const kept = [];
      for (const item of items) {
        try {
          const response = await fetch('api/note', {
            method: 'POST',
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(item)
          });
          if (!response.ok) kept.push(item);
        } catch (error) {
          kept.push(item);
        }
      }
      write(kept);
      return items.length - kept.length;
    }
    window.flushQueue = flush;
    window.addEventListener('online', () => { flush(); });
  }

  statusBar();
  drawing();
  tags();
  search();
  dragAndDrop();
  download();
  queue();
})();

// Keyboard shortcuts, a filter row and an export that carries its own checksum.
(function () {
  const isTyping = (node) => node && /^(INPUT|TEXTAREA)$/.test(node.tagName);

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
      if (editor && !editor.hidden) editor.hidden = true;
    }
  });

  function filters() {
    const row = document.createElement('div');
    row.className = 'toolbar';
    row.innerHTML = '<button type="button" data-filter="all">All</button>' +
                    '<button type="button" data-filter="pinned">Pinned</button>';
    const header = document.querySelector('.titlebar');
    if (header && header.parentNode) header.parentNode.insertBefore(row, header.nextSibling);
    row.addEventListener('click', (event) => {
      const filter = event.target.dataset.filter;
      if (!filter) return;
      document.querySelectorAll('.note, .card').forEach((node) => {
        const pinned = node.dataset.pinned === 'true' || /pinned/i.test(node.textContent);
        node.style.display = filter === 'pinned' && !pinned ? 'none' : '';
      });
    });
  }

  async function sha256(text) {
    const bytes = new TextEncoder().encode(text);
    const digest = await crypto.subtle.digest('SHA-256', bytes);
    return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
  }

  window.exportNotes = async () => {
    const body = document.body.innerText;
    const checksum = await sha256(body);
    const blob = new Blob([JSON.stringify({checksum, text: body}, null, 2)], {type: 'application/json'});
    const link = document.createElement('a');
    link.download = 'elite-memo-export.json';
    link.href = URL.createObjectURL(blob);
    link.click();
    URL.revokeObjectURL(link.href);
    return checksum;
  };

  filters();
})();

// Desktop zoom: ctrl+wheel and pinch are what make the view jump while drawing.
(function () {
  window.addEventListener('wheel', (event) => {
    if (event.ctrlKey) event.preventDefault();
  }, {passive: false});

  document.addEventListener('gesturestart', (event) => event.preventDefault());
  document.addEventListener('gesturechange', (event) => event.preventDefault());
  document.addEventListener('gestureend', (event) => event.preventDefault());

  let lastTouch = 0;
  document.addEventListener('touchend', (event) => {
    const now = Date.now();
    if (now - lastTouch < 300 && event.touches.length === 0) event.preventDefault();
    lastTouch = now;
  }, {passive: false});
})();
