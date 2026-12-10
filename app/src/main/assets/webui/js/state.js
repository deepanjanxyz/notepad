(function (global) {
  "use strict";

  var listeners = [];
  var state = {
    notes: [],
    query: "",
    filter: "all",
    sort: "updated",
    currentId: null,
    selection: [],
    editable: false
  };

  function emit() {
    listeners.forEach(function (listener) { listener(state); });
  }

  function matches(note) {
    if (state.filter === "pinned" && !note.pinned) return false;
    if (state.filter === "archived" && !note.archived) return false;
    if (state.filter === "all" && note.archived) return false;
    var term = state.query.trim().toLowerCase();
    if (!term) return true;
    return (note.title + " " + note.preview + " " + note.label).toLowerCase().indexOf(term) !== -1;
  }

  function compare(a, b) {
    if (state.sort === "title") return (a.title || "").localeCompare(b.title || "");
    if (state.sort === "created") return (b.createdAt || 0) - (a.createdAt || 0);
    return (b.updatedAt || 0) - (a.updatedAt || 0);
  }

  global.Store = {
    get: function () { return state; },
    subscribe: function (listener) { listeners.push(listener); },
    visible: function () { return state.notes.filter(matches).sort(compare); },
    setNotes: function (notes, editable) {
      state.notes = notes || [];
      state.editable = !!editable;
      emit();
    },
    setQuery: function (value) { state.query = value; emit(); },
    setFilter: function (value) { state.filter = value; emit(); },
    setSort: function (value) { state.sort = value; emit(); },
    open: function (id) { state.currentId = id; emit(); },
    isSelected: function (id) { return state.selection.indexOf(id) !== -1; },
    toggleSelection: function (id) {
      var index = state.selection.indexOf(id);
      if (index === -1) state.selection.push(id); else state.selection.splice(index, 1);
      emit();
    },
    clearSelection: function () { state.selection = []; emit(); },
    find: function (id) {
      for (var i = 0; i < state.notes.length; i += 1) {
        if (state.notes[i].id === id) return state.notes[i];
      }
      return null;
    },
    replaceNote: function (id, changes) {
      state.notes = state.notes.map(function (note) {
        return note.id === id ? Object.assign({}, note, changes) : note;
      });
      emit();
    }
  };
})(window);
