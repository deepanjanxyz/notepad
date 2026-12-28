(function () {
  const label = document.getElementById('connection');
  if (!label) return;

  let transport = 'connecting';
  let editable = window.noteEditable;

  function renderState() {
    let state = transport;
    let text = 'Connecting…';
    if (transport === 'online') {
      if (editable === false) {
        state = 'readonly';
        text = 'Read only';
      } else {
        state = 'online';
        text = 'HTTPS connected';
      }
    } else if (transport === 'offline') {
      state = 'offline';
      text = navigator.onLine === false ? 'Device offline' : 'Connection lost';
    } else {
      state = 'connecting';
      text = 'Reconnecting…';
    }
    label.dataset.state = state;
    label.textContent = text;
    if (window.setStatusBar) window.setStatusBar(state, text);
  }

  function setConnectionState(nextTransport, nextEditable) {
    if (typeof nextTransport === 'string') transport = nextTransport;
    if (typeof nextEditable === 'boolean') editable = nextEditable;
    renderState();
  }

  window.setConnectionState = setConnectionState;

  function recover() {
    const flush = window.flushQueue ? window.flushQueue() : Promise.resolve(0);
    flush.finally(() => {
      if (window.loadNotes) window.loadNotes();
    });
  }

  // The companion serves this UI over HTTPS and implements the events endpoint.
  // Static previews do not provide that API; opening EventSource there only emits
  // noisy connection errors and leaves the status bar stuck in a false reconnect loop.
  if (!('EventSource' in window) || window.location.protocol !== 'https:') {
    if (window.location.protocol === 'https:') setInterval(recover, 30000);
    return;
  }

  const source = new EventSource('api/events');
  source.onopen = () => {
    setConnectionState('online');
    recover();
  };
  source.onerror = () => {
    // Do not call close() so EventSource keeps reconnecting automatically.
    setConnectionState('offline');
  };
  source.onmessage = () => {
    if (window.loadNotes) window.loadNotes();
  };

  window.addEventListener('offline', () => setConnectionState('offline'));
  window.addEventListener('online', () => {
    setConnectionState('connecting');
    recover();
  });
})();
