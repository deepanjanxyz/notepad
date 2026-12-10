(function (global) {
  "use strict";

  var searchEl = document.getElementById("search");
  var sortEl = document.getElementById("sortSelect");
  var connectionEl = document.getElementById("connection");
  var themeButton = document.getElementById("themeButton");
  var searchTimer = 0;

  searchEl.addEventListener("input", function () {
    global.clearTimeout(searchTimer);
    searchTimer = global.setTimeout(function () {
      global.Store.setQuery(searchEl.value);
    }, 120);
  });

  sortEl.addEventListener("change", function () {
    global.Store.setSort(sortEl.value);
  });

  Array.prototype.forEach.call(document.querySelectorAll(".chip"), function (chip) {
    chip.addEventListener("click", function () {
      Array.prototype.forEach.call(document.querySelectorAll(".chip"), function (other) {
        other.classList.toggle("is-active", other === chip);
      });
      global.Store.setFilter(chip.dataset.filter);
    });
  });

  document.getElementById("backButton").addEventListener("click", function () {
    global.Editor.close();
  });

  themeButton.addEventListener("click", function () {
    var root = document.documentElement;
    var dark = root.getAttribute("data-theme") === "dark" ||
      (!root.getAttribute("data-theme") && global.matchMedia("(prefers-color-scheme: dark)").matches);
    root.setAttribute("data-theme", dark ? "light" : "dark");
    try { global.localStorage.setItem("theme", dark ? "light" : "dark"); } catch (error) { /* private mode */ }
  });

  try {
    var saved = global.localStorage.getItem("theme");
    if (saved) document.documentElement.setAttribute("data-theme", saved);
  } catch (error) { /* private mode */ }

  function load() {
    global.Api.notes().then(function (payload) {
      global.Store.setNotes(payload.notes, payload.editable);
      connectionEl.textContent = payload.editable ? "Connected" : "Read only";
    }).catch(function () {
      connectionEl.textContent = "Not reachable";
    });
  }

  document.body.setAttribute("data-view", "list");
  load();
  global.setInterval(load, 60000);
})(window);
