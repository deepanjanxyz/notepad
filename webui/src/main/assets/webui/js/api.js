(function (global) {
  "use strict";

  function request(path, options) {
    var settings = options || {};
    return fetch(path, {
      method: settings.method || "GET",
      headers: settings.body ? { "Content-Type": "application/json" } : undefined,
      body: settings.body ? JSON.stringify(settings.body) : undefined,
      credentials: "same-origin",
      cache: "no-store"
    }).then(function (response) {
      if (response.status === 401) {
        global.location.assign("/login");
        throw new Error("unauthorised");
      }
      return response;
    });
  }

  function json(path) {
    return request(path).then(function (response) {
      if (!response.ok) throw new Error("HTTP " + response.status);
      return response.json();
    });
  }

  function write(body) {
    return request("api/note", { method: "POST", body: body }).then(function (response) {
      return response.json().catch(function () { return {}; }).then(function (payload) {
        if (!response.ok || payload.error) {
          throw new Error(payload.error || "HTTP " + response.status);
        }
        return payload;
      });
    });
  }

  global.Api = {
    notes: function () { return json("api/notes"); },
    note: function (id) { return json("api/note?id=" + encodeURIComponent(id)); },
    rename: function (id, title) {
      return request("api/title", { method: "POST", body: { id: id, title: title } })
        .then(function (response) {
          if (!response.ok) throw new Error("rename rejected");
          return true;
        });
    },
    save: function (note) {
      return write({
        action: "save",
        id: note.id || "0",
        title: note.title || "",
        content: note.content || "",
        colorIndex: note.colorIndex || 0,
        tags: note.tags || [],
        pinned: !!note.pinned
      });
    },
    pin: function (id, pinned) { return write({ action: "pin", id: String(id), pinned: !!pinned }); },
    trash: function (id) { return write({ action: "trash", id: String(id) }); },
    archive: function (id) { return write({ action: "archive", id: String(id) }); },
    restore: function (id) { return write({ action: "restore", id: String(id) }); }
  };
})(window);
