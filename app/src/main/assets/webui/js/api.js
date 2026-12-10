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

  global.Api = {
    notes: function () { return json("api/notes"); },
    note: function (id) { return json("api/note?id=" + encodeURIComponent(id)); },
    rename: function (id, title) {
      return request("api/title", { method: "POST", body: { id: id, title: title } })
        .then(function (response) {
          if (!response.ok) throw new Error("rename rejected");
          return true;
        });
    }
  };
})(window);
