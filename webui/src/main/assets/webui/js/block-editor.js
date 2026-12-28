(function () {
  const CHECK_RE = /^(\s*)(?:-\s*)?\[([ xX])\]\s*(.*)$/;
  const BULLET_RE = /^(\s*)-\s+(?!\[)(.*)$/;
  const NUMBER_RE = /^(\s*)(\d+)\.\s+(.*)$/;
  const HEADING_RE = /^(#{1,2})\s+(.*)$/;

  let blocks = [];
  let activeIndex = 0;

  function makeTickSvg() {
    if (window.EliteMemoFormat && window.EliteMemoFormat.makeTickSvg) {
      return window.EliteMemoFormat.makeTickSvg();
    }
    const ns = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(ns, 'svg');
    svg.setAttribute('viewBox', '0 0 16 16');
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

  function sanitizeLinkUrl(raw) {
    const t = String(raw || '').trim();
    if (!t || /\s/.test(t)) return null;
    const lower = t.toLowerCase();
    if (lower.startsWith('https://') || lower.startsWith('http://') || lower.startsWith('mailto:') || lower.startsWith('tel:')) {
      return t;
    }
    if (t.indexOf(':') >= 0 && t.indexOf(':') < (t.indexOf('/') >= 0 ? t.indexOf('/') : t.length)) {
      return null;
    }
    if (t.includes('.') && !t.startsWith('.') && !t.endsWith('.')) {
      return 'https://' + t;
    }
    return null;
  }

  function linePrefixForBlock(b, olNum) {
    if (b.type === 'check') return b.checked ? '[x] ' : '[ ] ';
    if (b.type === 'ul') return '- ';
    if (b.type === 'ol') return olNum + '. ';
    return '';
  }

  function parseLine(line) {
    let m;
    if ((m = line.match(CHECK_RE))) {
      return { type: 'check', checked: m[2].toLowerCase() === 'x', text: m[3], prefixLen: m[0].length - m[3].length, inlineSpans: [], linkSpans: [] };
    }
    if ((m = line.match(BULLET_RE))) {
      return { type: 'ul', checked: false, text: m[2], prefixLen: m[0].length - m[2].length, inlineSpans: [], linkSpans: [] };
    }
    if ((m = line.match(NUMBER_RE))) {
      return { type: 'ol', checked: false, text: m[3], prefixLen: m[0].length - m[3].length, inlineSpans: [], linkSpans: [] };
    }
    if ((m = line.match(HEADING_RE))) {
      return { type: 'h', hKind: m[1].length === 1 ? 'H1' : 'H2', checked: false, text: m[2], prefixLen: m[0].length - m[2].length, inlineSpans: [], linkSpans: [] };
    }
    return { type: 'p', checked: false, text: line, prefixLen: 0, inlineSpans: [], linkSpans: [] };
  }

  function normalizeSpans(spans, len) {
    if (!spans || !spans.length || len <= 0) return [];
    const byKind = { B: [], I: [], U: [], S: [] };
    spans.forEach((sp) => {
      if (!byKind[sp.kind]) return;
      const s = Math.max(0, Math.min(len, sp.start));
      const e = Math.max(0, Math.min(len, sp.end));
      if (e > s) byKind[sp.kind].push({ start: s, end: e, kind: sp.kind });
    });
    const out = [];
    ['B', 'I', 'U', 'S'].forEach((kind) => {
      const list = byKind[kind].sort((a, b) => a.start - b.start || a.end - b.end);
      let cur = null;
      list.forEach((nx) => {
        if (!cur) cur = { start: nx.start, end: nx.end, kind };
        else if (nx.start <= cur.end) cur.end = Math.max(cur.end, nx.end);
        else { out.push(cur); cur = { start: nx.start, end: nx.end, kind }; }
      });
      if (cur) out.push(cur);
    });
    return out.sort((a, b) => a.start - b.start || a.end - b.end);
  }

  function normalizeLinks(links, len) {
    if (!links || !links.length || len <= 0) return [];
    const sorted = links
      .map((l) => {
        const url = sanitizeLinkUrl(l.url);
        const s = Math.max(0, Math.min(len, l.start));
        const e = Math.max(0, Math.min(len, l.end));
        return (url && e > s) ? { start: s, end: e, url } : null;
      })
      .filter(Boolean)
      .sort((a, b) => a.start - b.start || a.end - b.end);
    const out = [];
    sorted.forEach((nx) => {
      const prev = out[out.length - 1];
      if (!prev) out.push(nx);
      else if (nx.start <= prev.end && nx.url === prev.url) prev.end = Math.max(prev.end, nx.end);
      else if (nx.start < prev.end) { if (nx.end > prev.end) out.push({ start: prev.end, end: nx.end, url: nx.url }); }
      else out.push(nx);
    });
    return out;
  }

  // Extract plain text + inline (B/I/U/S) and link (L) spans directly from a contentEditable row
  function extractFromEditable(editEl) {
    let text = '';
    const inlineSpans = [];
    const linkSpans = [];

    function walk(node, active) {
      if (node.nodeType === Node.TEXT_NODE) {
        const t = node.nodeValue || '';
        if (!t) return;
        const start = text.length;
        text += t;
        const end = text.length;
        if (active.B) inlineSpans.push({ start, end, kind: 'B' });
        if (active.I) inlineSpans.push({ start, end, kind: 'I' });
        if (active.U) inlineSpans.push({ start, end, kind: 'U' });
        if (active.S) inlineSpans.push({ start, end, kind: 'S' });
        if (active.L) linkSpans.push({ start, end, url: active.L });
        return;
      }
      if (node.nodeType !== Node.ELEMENT_NODE) return;
      const tag = node.tagName.toUpperCase();
      if (tag === 'BR') {
        if (node.nextSibling) text += '\n';
        return;
      }
      if ((tag === 'DIV' || tag === 'P') && text.length > 0 && !text.endsWith('\n')) {
        text += '\n';
      }
      const next = { B: active.B, I: active.I, U: active.U, S: active.S, L: active.L };
      if (tag === 'B' || tag === 'STRONG') next.B = true;
      if (tag === 'I' || tag === 'EM') next.I = true;
      if (tag === 'U') next.U = true;
      if (tag === 'S' || tag === 'STRIKE' || tag === 'DEL') next.S = true;
      if (tag === 'A' && node.getAttribute('href')) {
        const safe = sanitizeLinkUrl(node.getAttribute('href'));
        if (safe) next.L = safe;
      }
      const st = node.getAttribute('style') || '';
      if (/font-weight\s*:\s*(bold|[6-9]00)/i.test(st)) next.B = true;
      if (/font-style\s*:\s*italic/i.test(st)) next.I = true;
      if (/text-decoration[^;]*underline/i.test(st)) next.U = true;
      if (/text-decoration[^;]*line-through/i.test(st)) next.S = true;
      for (let i = 0; i < node.childNodes.length; i++) {
        walk(node.childNodes[i], next);
      }
    }

    walk(editEl, { B: false, I: false, U: false, S: false, L: null });
    return {
      text,
      inlineSpans: normalizeSpans(inlineSpans, text.length),
      linkSpans: normalizeLinks(linkSpans, text.length)
    };
  }

  // Render a block's text + inline/link spans as real DOM elements inside contentEditable
  function populateEditable(editEl, b) {
    const text = b.text || '';
    const inlineSpans = normalizeSpans(b.inlineSpans || [], text.length);
    const linkSpans = normalizeLinks(b.linkSpans || [], text.length);
    if (!text) {
      editEl.textContent = '';
      return;
    }
    if (!inlineSpans.length && !linkSpans.length) {
      editEl.textContent = text;
      return;
    }
    const cuts = new Set([0, text.length]);
    inlineSpans.forEach((sp) => { cuts.add(sp.start); cuts.add(sp.end); });
    linkSpans.forEach((sp) => { cuts.add(sp.start); cuts.add(sp.end); });
    const pts = Array.from(cuts).sort((a, b) => a - b);

    const frag = document.createDocumentFragment();
    for (let i = 0; i < pts.length - 1; i++) {
      const s = pts[i];
      const e = pts[i + 1];
      if (e <= s) continue;
      let node = document.createTextNode(text.slice(s, e));
      const lnk = linkSpans.find((sp) => sp.start <= s && sp.end >= e);
      if (lnk) {
        const a = document.createElement('a');
        a.className = 'em-inline-link';
        a.href = lnk.url;
        a.target = '_blank';
        a.rel = 'noopener noreferrer';
        a.appendChild(node);
        node = a;
      }
      if (inlineSpans.some((sp) => sp.kind === 'S' && sp.start <= s && sp.end >= e)) {
        const el = document.createElement('s'); el.appendChild(node); node = el;
      }
      if (inlineSpans.some((sp) => sp.kind === 'U' && sp.start <= s && sp.end >= e)) {
        const el = document.createElement('u'); el.appendChild(node); node = el;
      }
      if (inlineSpans.some((sp) => sp.kind === 'I' && sp.start <= s && sp.end >= e)) {
        const el = document.createElement('i'); el.appendChild(node); node = el;
      }
      if (inlineSpans.some((sp) => sp.kind === 'B' && sp.start <= s && sp.end >= e)) {
        const el = document.createElement('b'); el.appendChild(node); node = el;
      }
      frag.appendChild(node);
    }
    editEl.replaceChildren(frag);
  }

  function serializeWithStyles() {
    let olNum = 0;
    const lines = [];
    const blockMeta = [];
    const inlineMeta = [];
    const linkMeta = [];
    let lineStart = 0;
    let lineIndex = 0;

    blocks.forEach((b) => {
      if (b.type === 'ol') olNum += 1;
      else olNum = 0;

      const prefix = linePrefixForBlock(b, olNum);
      const itemText = b.text || '';
      const line = prefix + itemText;
      lines.push(line);

      if (b.type === 'h' && itemText.trim()) {
        blockMeta.push((b.hKind === 'H1' ? 'H1:' : 'H2:') + lineIndex);
      }

      const itemStart = lineStart + prefix.length;
      normalizeSpans(b.inlineSpans || [], itemText.length).forEach((sp) => {
        inlineMeta.push(sp.kind + ':' + (itemStart + sp.start) + ',' + (itemStart + sp.end));
      });
      normalizeLinks(b.linkSpans || [], itemText.length).forEach((sp) => {
        linkMeta.push('L:' + (itemStart + sp.start) + ',' + (itemStart + sp.end) + ':' + sp.url);
      });

      lineStart += line.length + 1;
      lineIndex += line.split('\n').length;
    });

    const text = lines.join('\n');
    const allMeta = [...blockMeta, ...inlineMeta, ...linkMeta];
    const footer = allMeta.length ? ('\n---RICH_STYLES_V1---\n' + allMeta.join('\n')) : '';
    return { text, footer };
  }

  function serializeBlocks() {
    return serializeWithStyles().text;
  }

  function syncToTextarea() {
    const body = document.getElementById('body');
    if (!body) return;
    const { text, footer } = serializeWithStyles();
    window._emCurrentFooter = footer;
    body.value = text;
    body.dispatchEvent(new Event('input', { bubbles: true }));
    const audioKey = JSON.stringify(Array.isArray(window._emCurrentAudioLines) ? window._emCurrentAudioLines : []);
    if (window._emLastRenderedAudioKey !== audioKey) {
      window._emLastRenderedAudioKey = audioKey;
      renderInlineExtras();
    }
  }

  function getSelectionOffsets(editEl) {
    const sel = window.getSelection();
    if (!sel || !sel.rangeCount || !editEl.contains(sel.anchorNode)) return null;
    const r = sel.getRangeAt(0);
    const startR = r.cloneRange();
    startR.selectNodeContents(editEl);
    startR.setEnd(r.startContainer, r.startOffset);
    const endR = r.cloneRange();
    endR.selectNodeContents(editEl);
    endR.setEnd(r.endContainer, r.endOffset);
    const s = startR.toString().length;
    const e = endR.toString().length;
    return { start: Math.min(s, e), end: Math.max(s, e) };
  }

  function restoreSelectionOffsets(editEl, start, end) {
    const sel = window.getSelection();
    if (!sel) return;
    const range = document.createRange();
    let pos = 0;
    let startSet = false;
    let endSet = false;

    function walk(node) {
      if (endSet) return;
      if (node.nodeType === Node.TEXT_NODE) {
        const len = (node.nodeValue || '').length;
        if (!startSet && start >= pos && start <= pos + len) {
          range.setStart(node, start - pos);
          startSet = true;
        }
        if (!endSet && end >= pos && end <= pos + len) {
          range.setEnd(node, end - pos);
          endSet = true;
        }
        pos += len;
        return;
      }
      for (let i = 0; i < node.childNodes.length; i++) {
        walk(node.childNodes[i]);
      }
    }

    walk(editEl);
    if (!startSet) {
      range.selectNodeContents(editEl);
      range.collapse(false);
    } else if (!endSet) {
      range.collapse(true);
    }
    sel.removeAllRanges();
    sel.addRange(range);
  }

  function focusBlock(index, atEnd) {
    const host = document.getElementById('blockEditor');
    if (!host) return;
    const rows = host.querySelectorAll('.em-blk-text');
    const safeIdx = Math.max(0, Math.min(index, rows.length - 1));
    const target = rows[safeIdx];
    if (!target) return;
    activeIndex = safeIdx;
    target.focus();
    const sel = window.getSelection();
    if (!sel) return;
    const range = document.createRange();
    range.selectNodeContents(target);
    range.collapse(!atEnd);
    sel.removeAllRanges();
    sel.addRange(range);
  }

  function renderInlineExtras() {
    const extras = document.getElementById('editorExtras');
    if (!extras || !window.EliteMemoFormat) return;
    const fmt = window.EliteMemoFormat;
    const frag = document.createDocumentFragment();
    let has = false;

    const audioLines = Array.isArray(window._emCurrentAudioLines) ? window._emCurrentAudioLines : [];
    if (audioLines.length) {
      const wrap = document.createElement('div');
      wrap.className = 'em-editor-audio-list';
      audioLines.forEach((ref, i) => {
        if (fmt.buildAudioPlayButton) {
          wrap.appendChild(fmt.buildAudioPlayButton(ref, false));
        } else {
          const chip = document.createElement('div');
          chip.className = 'em-audio-chip';
          chip.textContent = '\uD83C\uDFA4 Voice note ' + (audioLines.length > 1 ? i + 1 : '');
          wrap.appendChild(chip);
        }
      });
      frag.appendChild(wrap);
      has = true;
    }

    const remText = (typeof current !== 'undefined' && current) ? fmt.formatReminder(current.reminderTime) : '';
    if (remText) {
      const pill = document.createElement('div');
      pill.className = 'em-reminder-pill';
      pill.textContent = '\u23F0 ' + remText;
      frag.appendChild(pill);
      has = true;
    }

    const { text, footer } = serializeWithStyles();
    const links = fmt.extractLinksFromText(text, footer);
    if (links.length) {
      const list = document.createElement('div');
      list.className = 'em-link-list';
      links.forEach((lnk) => list.appendChild(fmt.buildLinkCard(lnk)));
      frag.appendChild(list);
      has = true;
    }

    extras.replaceChildren(frag);
    extras.hidden = !has;
  }

  function renderBlocks() {
    const host = document.getElementById('blockEditor');
    if (!host) return;
    const frag = document.createDocumentFragment();
    let olCounter = 0;

    blocks.forEach((b, idx) => {
      if (b.type === 'ol') olCounter += 1;
      else olCounter = 0;

      const row = document.createElement('div');
      const hClass = b.type === 'h' ? (' em-blk-h ' + (b.hKind === 'H1' ? 'em-blk-h1' : 'em-blk-h2')) : '';
      row.className = 'em-blk-row em-blk-' + b.type + hClass + (b.checked ? ' is-checked' : '');
      row.dataset.index = String(idx);

      if (b.type === 'check') {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'em-check-btn' + (b.checked ? ' is-checked' : '');
        btn.setAttribute('aria-label', b.checked ? 'Mark unchecked' : 'Mark checked');
        btn.setAttribute('aria-pressed', String(b.checked));
        if (b.checked) btn.appendChild(makeTickSvg());
        btn.addEventListener('click', (e) => {
          e.preventDefault();
          b.checked = !b.checked;
          row.classList.toggle('is-checked', b.checked);
          btn.classList.toggle('is-checked', b.checked);
          btn.setAttribute('aria-pressed', String(b.checked));
          btn.replaceChildren();
          if (b.checked) btn.appendChild(makeTickSvg());
          syncToTextarea();
        });
        row.appendChild(btn);
      } else if (b.type === 'ul') {
        const dot = document.createElement('span');
        dot.className = 'em-blk-marker';
        dot.textContent = '\u2022';
        row.appendChild(dot);
      } else if (b.type === 'ol') {
        const num = document.createElement('span');
        num.className = 'em-blk-marker';
        num.textContent = olCounter + '.';
        row.appendChild(num);
      }

      const edit = document.createElement('div');
      edit.className = 'em-blk-text';
      edit.contentEditable = (typeof window.noteEditable === 'boolean' && !window.noteEditable) ? 'false' : 'true';
      edit.spellcheck = true;
      populateEditable(edit, b);
      if (blocks.length === 1 && b.type === 'p' && !b.text) {
        edit.dataset.placeholder = 'Start writing…';
      }

      edit.addEventListener('focus', () => { activeIndex = idx; });
      edit.addEventListener('input', () => {
        const extracted = extractFromEditable(edit);
        const val = extracted.text;
        // Auto-convert typed prefixes into real visual blocks
        if (b.type === 'p') {
          if (/^\[\]\s+$/.test(val) || /^\[ \]\s+$/.test(val) || /^-\s*\[\s*\]\s+$/.test(val)) {
            b.type = 'check'; b.checked = false; b.text = ''; b.inlineSpans = []; b.linkSpans = [];
            renderBlocks(); focusBlock(idx, true); syncToTextarea(); return;
          }
          if (/^\[[xX]\]\s+$/.test(val)) {
            b.type = 'check'; b.checked = true; b.text = ''; b.inlineSpans = []; b.linkSpans = [];
            renderBlocks(); focusBlock(idx, true); syncToTextarea(); return;
          }
          if (/^-\s+$/.test(val)) {
            b.type = 'ul'; b.text = ''; b.inlineSpans = []; b.linkSpans = [];
            renderBlocks(); focusBlock(idx, true); syncToTextarea(); return;
          }
          if (/^1\.\s+$/.test(val)) {
            b.type = 'ol'; b.text = ''; b.inlineSpans = []; b.linkSpans = [];
            renderBlocks(); focusBlock(idx, true); syncToTextarea(); return;
          }
        }
        b.text = extracted.text;
        b.inlineSpans = extracted.inlineSpans;
        b.linkSpans = extracted.linkSpans;
        syncToTextarea();
      });

      edit.addEventListener('keydown', (e) => {
        if ((e.ctrlKey || e.metaKey) && !e.shiftKey && !e.altKey) {
          const k = e.key.toLowerCase();
          if (k === 'b' || k === 'i' || k === 'u') {
            e.preventDefault();
            window._emApplyBlockFormat(k);
            return;
          }
          if (k === 'd') {
            e.preventDefault();
            window._emApplyBlockFormat('dup');
            return;
          }
        }
        if (e.key === 'Enter' && !e.shiftKey) {
          e.preventDefault();
          const extracted = extractFromEditable(edit);
          b.text = extracted.text;
          b.inlineSpans = extracted.inlineSpans;
          b.linkSpans = extracted.linkSpans;

          const offsets = getSelectionOffsets(edit);
          const splitStart = offsets ? offsets.start : b.text.length;
          const splitEnd = offsets ? offsets.end : splitStart;
          if (!b.text.trim() && (b.type === 'check' || b.type === 'ul' || b.type === 'ol')) {
            b.type = 'p'; b.checked = false;
            renderBlocks(); focusBlock(idx, false); syncToTextarea(); return;
          }
          const beforeText = b.text.slice(0, splitStart);
          const afterText = b.text.slice(splitEnd);
          const beforeIn = b.inlineSpans.filter((s) => s.start < splitStart).map((s) => ({ start: s.start, end: Math.min(s.end, splitStart), kind: s.kind }));
          const afterIn = b.inlineSpans.filter((s) => s.end > splitEnd).map((s) => ({ start: Math.max(0, s.start - splitEnd), end: s.end - splitEnd, kind: s.kind }));
          const beforeLk = b.linkSpans.filter((s) => s.start < splitStart).map((s) => ({ start: s.start, end: Math.min(s.end, splitStart), url: s.url }));
          const afterLk = b.linkSpans.filter((s) => s.end > splitEnd).map((s) => ({ start: Math.max(0, s.start - splitEnd), end: s.end - splitEnd, url: s.url }));

          b.text = beforeText;
          b.inlineSpans = normalizeSpans(beforeIn, beforeText.length);
          b.linkSpans = normalizeLinks(beforeLk, beforeText.length);

          const nextType = (b.type === 'check' || b.type === 'ul' || b.type === 'ol') ? b.type : 'p';
          blocks.splice(idx + 1, 0, {
            type: nextType,
            checked: false,
            text: afterText,
            inlineSpans: normalizeSpans(afterIn, afterText.length),
            linkSpans: normalizeLinks(afterLk, afterText.length)
          });
          renderBlocks();
          focusBlock(idx + 1, false);
          syncToTextarea();
        } else if (e.key === 'Backspace') {
          const offsets = getSelectionOffsets(edit);
          const atStart = offsets && offsets.start === 0 && offsets.end === 0;
          if (atStart) {
            if (b.type !== 'p') {
              e.preventDefault();
              b.type = 'p'; b.checked = false;
              renderBlocks(); focusBlock(idx, false); syncToTextarea();
            } else if (idx > 0) {
              e.preventDefault();
              const prev = blocks[idx - 1];
              const prevLen = prev.text.length;
              prev.text += b.text;
              prev.inlineSpans = normalizeSpans([
                ...(prev.inlineSpans || []),
                ...(b.inlineSpans || []).map((s) => ({ start: s.start + prevLen, end: s.end + prevLen, kind: s.kind }))
              ], prev.text.length);
              prev.linkSpans = normalizeLinks([
                ...(prev.linkSpans || []),
                ...(b.linkSpans || []).map((s) => ({ start: s.start + prevLen, end: s.end + prevLen, url: s.url }))
              ], prev.text.length);
              blocks.splice(idx, 1);
              renderBlocks();
              const rows = document.getElementById('blockEditor').querySelectorAll('.em-blk-text');
              if (rows[idx - 1]) {
                activeIndex = idx - 1;
                rows[idx - 1].focus();
                restoreSelectionOffsets(rows[idx - 1], prevLen, prevLen);
              }
              syncToTextarea();
            }
          }
        }
      });

      row.appendChild(edit);
      frag.appendChild(row);
    });

    host.replaceChildren(frag);
    renderInlineExtras();
  }

  window._emLoadBlocksFromBody = function () {
    const body = document.getElementById('body');
    const text = body ? (body.value || '') : '';
    const lines = text.split('\n');
    const headingMap = new Map();
    const globalInline = [];
    const globalLinks = [];
    const rawFooter = window._emCurrentFooter || '';
    if (rawFooter) {
      rawFooter.split('\n').forEach((line) => {
        const t = line.trim();
        let m = t.match(/^(H[12]):([0-9]+)$/);
        if (m) {
          headingMap.set(parseInt(m[2], 10), m[1]);
          return;
        }
        m = t.match(/^([BIUS]):([0-9]+),([0-9]+)$/);
        if (m) {
          globalInline.push({ kind: m[1], start: parseInt(m[2], 10), end: parseInt(m[3], 10) });
          return;
        }
        m = t.match(/^L:([0-9]+),([0-9]+):(.+)$/);
        if (m) {
          globalLinks.push({ start: parseInt(m[1], 10), end: parseInt(m[2], 10), url: m[3] });
        }
      });
    }

    let lineStart = 0;
    blocks = lines.length
      ? lines.map((line, idx) => {
          const blk = parseLine(line);
          if (headingMap.has(idx)) {
            blk.type = 'h';
            blk.hKind = headingMap.get(idx);
          }
          const itemStart = lineStart + (blk.prefixLen || 0);
          const itemEnd = lineStart + line.length;
          const itemLen = blk.text.length;
          blk.inlineSpans = normalizeSpans(
            globalInline
              .filter((sp) => sp.start < itemEnd && sp.end > itemStart)
              .map((sp) => ({
                kind: sp.kind,
                start: Math.max(sp.start, itemStart) - itemStart,
                end: Math.min(sp.end, itemEnd) - itemStart
              })),
            itemLen
          );
          blk.linkSpans = normalizeLinks(
            globalLinks
              .filter((sp) => sp.start < itemEnd && sp.end > itemStart)
              .map((sp) => ({
                url: sp.url,
                start: Math.max(sp.start, itemStart) - itemStart,
                end: Math.min(sp.end, itemEnd) - itemStart
              })),
            itemLen
          );
          lineStart += line.length + 1;
          return blk;
        })
      : [{ type: 'p', checked: false, text: '', inlineSpans: [], linkSpans: [] }];

    activeIndex = 0;
    renderBlocks();
  };

  function toggleInlineOnSelection(kind) {
    const host = document.getElementById('blockEditor');
    if (!host) return;
    const rows = host.querySelectorAll('.em-blk-text');
    const idx = Math.max(0, Math.min(activeIndex, blocks.length - 1));
    const edit = rows[idx];
    const b = blocks[idx];
    if (!edit || !b) return;

    const offsets = getSelectionOffsets(edit);
    if (!offsets || offsets.end <= offsets.start) return;

    const extracted = extractFromEditable(edit);
    b.text = extracted.text;
    const s = offsets.start;
    const e = offsets.end;
    const curSpans = extracted.inlineSpans;
    const covered = curSpans.some((sp) => sp.kind === kind && sp.start <= s && sp.end >= e);
    let next;
    if (covered) {
      next = [];
      curSpans.forEach((sp) => {
        if (sp.kind !== kind || sp.end <= s || sp.start >= e) {
          next.push(sp);
        } else {
          if (sp.start < s) next.push({ start: sp.start, end: s, kind });
          if (sp.end > e) next.push({ start: e, end: sp.end, kind });
        }
      });
    } else {
      next = [...curSpans, { start: s, end: e, kind }];
    }
    b.inlineSpans = normalizeSpans(next, b.text.length);
    b.linkSpans = extracted.linkSpans;
    populateEditable(edit, b);
    restoreSelectionOffsets(edit, s, e);
    syncToTextarea();
  }

  window._emApplyBlockFormat = function (fmt) {
    if (!blocks.length) blocks = [{ type: 'p', checked: false, text: '', inlineSpans: [], linkSpans: [] }];
    const idx = Math.max(0, Math.min(activeIndex, blocks.length - 1));
    const b = blocks[idx];
    if (fmt === 'check') {
      b.type = b.type === 'check' ? 'p' : 'check';
      if (b.type !== 'check') b.checked = false;
    } else if (fmt === 'ul') {
      b.type = b.type === 'ul' ? 'p' : 'ul';
    } else if (fmt === 'ol') {
      b.type = b.type === 'ol' ? 'p' : 'ol';
    } else if (fmt === 'h1' || fmt === 'h') {
      if (b.type === 'h' && b.hKind === 'H1') b.type = 'p';
      else { b.type = 'h'; b.hKind = 'H1'; }
    } else if (fmt === 'h2') {
      if (b.type === 'h' && b.hKind === 'H2') b.type = 'p';
      else { b.type = 'h'; b.hKind = 'H2'; }
    } else if (fmt === 'dup') {
      blocks.splice(idx + 1, 0, {
        type: b.type,
        hKind: b.hKind,
        checked: b.checked,
        text: b.text,
        inlineSpans: (b.inlineSpans || []).map((s) => ({ ...s })),
        linkSpans: (b.linkSpans || []).map((s) => ({ ...s }))
      });
      renderBlocks(); focusBlock(idx + 1, true); syncToTextarea(); return;
    } else if (fmt === 'b' || fmt === 'i' || fmt === 'u' || fmt === 's') {
      toggleInlineOnSelection(fmt.toUpperCase());
      return;
    } else if (fmt === 'link') {
      const host = document.getElementById('blockEditor');
      const edit = host ? host.querySelectorAll('.em-blk-text')[idx] : null;
      const offsets = edit ? getSelectionOffsets(edit) : null;
      const rawUrl = window.prompt('Enter link URL (https://...)');
      const safeUrl = sanitizeLinkUrl(rawUrl);
      if (!safeUrl) return;
      if (edit && offsets && offsets.end > offsets.start) {
        const extracted = extractFromEditable(edit);
        b.text = extracted.text;
        b.inlineSpans = extracted.inlineSpans;
        b.linkSpans = normalizeLinks([...extracted.linkSpans, { start: offsets.start, end: offsets.end, url: safeUrl }], b.text.length);
        populateEditable(edit, b);
        restoreSelectionOffsets(edit, offsets.start, offsets.end);
        syncToTextarea();
        return;
      }
      const sep = b.text ? ' ' : '';
      const start = b.text.length + sep.length;
      b.text = b.text + sep + safeUrl;
      b.linkSpans = normalizeLinks([...(b.linkSpans || []), { start, end: start + safeUrl.length, url: safeUrl }], b.text.length);
    } else {
      return;
    }
    renderBlocks();
    focusBlock(idx, true);
    syncToTextarea();
  };
})();
