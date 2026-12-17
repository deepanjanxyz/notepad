// Keeps the status honest: an event stream marks the connection up or down the
// moment it changes, instead of waiting for the next poll.
(function () {
  const label = document.getElementById("connection");
  if (!label) return;

  function setState(state, text) {
    label.dataset.state = state;
    label.textContent = text;
  }

  function poll() {
    setInterval(() => { if (window.loadNotes) window.loadNotes(); }, 60000);
  }

  if (!("EventSource" in window)) { poll(); return; }

  let source;
  let retry = 1000;

  function connect() {
    source = new EventSource("api/events");
    source.onopen = () => { retry = 1000; setState("online", "Connected"); };
    source.onerror = () => {
      // The stream closed: say so now, then try again with a growing pause.
      setState("offline", "Connection lost");
      source.close();
      setTimeout(connect, retry);
      retry = Math.min(retry * 2, 15000);
    };
    source.onmessage = (event) => {
      try {
        const payload = JSON.parse(event.data);
        if (payload.notes && window.app) window.app.set_notes(JSON.stringify(payload.notes));
      } catch (ignored) { /* a heartbeat is not JSON we need */ }
      if (window.loadNotes) window.loadNotes();
    };
  }

  connect();
  window.addEventListener("offline", () => setState("offline", "Device offline"));
  window.addEventListener("online", () => { setState("online", "Connected"); connect(); });
})();
