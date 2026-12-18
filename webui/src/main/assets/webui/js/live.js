// The browser reconnects an EventSource by itself, so this only mirrors the state
// into the status bar and never calls close() on an error.
(function () {
  const label = document.getElementById('connection');
  if (!label) return;

  function setState(state, text) {
    label.dataset.state = state;
    label.textContent = text;
    if (window.setStatusBar) window.setStatusBar(state, text);
  }

  if (!('EventSource' in window)) {
    setInterval(() => { if (window.loadNotes) window.loadNotes(); }, 60000);
    return;
  }

  const source = new EventSource('api/events');
  source.onopen = () => setState('online', 'Connected');
  source.onerror = () => setState('offline', 'Connection lost');
  source.onmessage = (event) => {
    if (window.loadNotes) window.loadNotes();
  };

  window.addEventListener('offline', () => setState('offline', 'Device offline'));
  window.addEventListener('online', () => setState('connecting', 'Reconnecting…'));
})();
