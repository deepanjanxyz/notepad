(function (global) {
  "use strict";

  // Mirrors DrawingSerializer in the app: the note body carries the drawing as text, so a
  // drawing made here opens in Elite Memo Pro and one made there opens here.
  var PREFIX = "[DRAWING_V1]";
  var TEXT_SEPARATOR = "\n---KEEP_TEXT_BODY---\n";

  function isDrawing(content) {
    return (content || "").indexOf(PREFIX) === 0;
  }

  function toHex(value) {
    return (value >>> 0).toString(16);
  }

  function fixed(value, digits) {
    return Number(value).toFixed(digits);
  }

  function serialize(strokes, backgroundColor, textPart) {
    var lines = [PREFIX, "BG:" + toHex(backgroundColor)];
    strokes.forEach(function (stroke) {
      if (!stroke.points.length) return;
      var meta = "S:" + toHex(stroke.color) + "," +
        fixed(stroke.strokeWidth, 1) + "," +
        fixed(stroke.alpha, 2) + "," +
        (stroke.highlighter ? "1" : "0") + ":";
      var points = stroke.points.map(function (point) {
        return fixed(point.x, 1) + "," + fixed(point.y, 1);
      }).join(";");
      lines.push(meta + points);
    });
    var drawing = lines.join("\n") + "\n";
    if (!textPart) return drawing;
    return drawing + TEXT_SEPARATOR + textPart;
  }

  function parse(content) {
    var result = { strokes: [], backgroundColor: 0xFFFFFFFF, text: "" };
    if (!isDrawing(content)) {
      result.text = content || "";
      return result;
    }
    var split = content.indexOf(TEXT_SEPARATOR);
    var drawingPart = split >= 0 ? content.slice(0, split) : content;
    result.text = split >= 0 ? content.slice(split + TEXT_SEPARATOR.length) : "";

    drawingPart.split("\n").forEach(function (line) {
      var trimmed = line.trim();
      if (trimmed.indexOf("BG:") === 0) {
        result.backgroundColor = parseInt(trimmed.slice(3), 16) >>> 0;
        return;
      }
      if (trimmed.indexOf("S:") !== 0) return;
      var body = trimmed.slice(2);
      var colon = body.indexOf(":");
      if (colon < 0) return;
      var meta = body.slice(0, colon).split(",");
      var points = body.slice(colon + 1).split(";").map(function (pair) {
        var coords = pair.split(",");
        if (coords.length !== 2) return null;
        var x = parseFloat(coords[0]);
        var y = parseFloat(coords[1]);
        return isNaN(x) || isNaN(y) ? null : { x: x, y: y };
      }).filter(Boolean);
      if (!points.length) return;
      result.strokes.push({
        color: parseInt(meta[0], 16) >>> 0 || 0xFF000000,
        strokeWidth: parseFloat(meta[1]) || 6,
        alpha: parseFloat(meta[2]) || 1,
        highlighter: meta[3] === "1",
        points: points
      });
    });
    return result;
  }

  function cssColor(argb, alpha) {
    var r = (argb >>> 16) & 255;
    var g = (argb >>> 8) & 255;
    var b = argb & 255;
    return "rgba(" + r + "," + g + "," + b + "," + (alpha === undefined ? 1 : alpha) + ")";
  }

  global.DrawingFormat = {
    isDrawing: isDrawing,
    serialize: serialize,
    parse: parse,
    cssColor: cssColor,
    WIDTH: 1000,
    HEIGHT: 1400
  };
})(window);

(function (global) {
  "use strict";

  var format = global.DrawingFormat;
  var canvas = document.getElementById("drawingCanvas");
  var colourRow = document.getElementById("drawingColours");
  var surface = document.getElementById("drawingSurface");
  var context = canvas.getContext("2d");

  var PALETTE = [
    0xFF1B1B1F, 0xFFEA4335, 0xFFFBBC04, 0xFF34A853,
    0xFF00B0FF, 0xFFAB47BC, 0xFF8D6E63, 0xFFFFFFFF,
    0xFF1565C0, 0xFF6A1B9A, 0xFFC2185B, 0xFF558B2F
  ];

  var strokes = [];
  var backgroundColor = 0xFFFFFFFF;
  var tool = "pen";
  var colour = PALETTE[0];
  var active = null;
  var changed = false;

  function paint() {
    context.save();
    context.fillStyle = format.cssColor(backgroundColor);
    context.fillRect(0, 0, canvas.width, canvas.height);
    strokes.forEach(function (stroke) {
      context.strokeStyle = format.cssColor(stroke.color, stroke.alpha);
      context.lineWidth = stroke.strokeWidth;
      context.lineCap = "round";
      context.lineJoin = "round";
      context.beginPath();
      stroke.points.forEach(function (point, index) {
        if (index === 0) context.moveTo(point.x, point.y);
        else context.lineTo(point.x, point.y);
      });
      context.stroke();
    });
    context.restore();
  }

  function pointFrom(event) {
    var box = canvas.getBoundingClientRect();
    return {
      x: (event.clientX - box.left) * (canvas.width / box.width),
      y: (event.clientY - box.top) * (canvas.height / box.height)
    };
  }

  function eraseAt(point) {
    var reach = 24;
    strokes = strokes.filter(function (stroke) {
      return !stroke.points.some(function (candidate) {
        return Math.abs(candidate.x - point.x) < reach && Math.abs(candidate.y - point.y) < reach;
      });
    });
    paint();
    changed = true;
  }

  canvas.addEventListener("pointerdown", function (event) {
    canvas.setPointerCapture(event.pointerId);
    var point = pointFrom(event);
    if (tool === "eraser") {
      eraseAt(point);
      return;
    }
    active = {
      color: colour,
      strokeWidth: tool === "highlighter" ? 22 : 5,
      alpha: tool === "highlighter" ? 0.35 : 1,
      highlighter: tool === "highlighter",
      points: [point]
    };
    strokes.push(active);
    paint();
  });

  canvas.addEventListener("pointermove", function (event) {
    if (!active) return;
    active.points.push(pointFrom(event));
    changed = true;
    paint();
  });

  ["pointerup", "pointercancel", "pointerleave"].forEach(function (name) {
    canvas.addEventListener(name, function () {
      active = null;
    });
  });

  function renderColours() {
    colourRow.textContent = "";
    PALETTE.forEach(function (value) {
      var button = document.createElement("button");
      button.type = "button";
      button.className = "swatch";
      button.style.background = format.cssColor(value);
      button.setAttribute("aria-label", "Colour");
      button.setAttribute("aria-pressed", value === colour ? "true" : "false");
      button.addEventListener("click", function () {
        colour = value;
        tool = "pen";
        renderColours();
      });
      colourRow.appendChild(button);
    });
  }

  Array.prototype.forEach.call(surface.querySelectorAll("[data-tool]"), function (button) {
    button.addEventListener("click", function () {
      var chosen = button.dataset.tool;
      if (chosen === "clear") {
        strokes = [];
        changed = true;
        paint();
        return;
      }
      tool = chosen;
      Array.prototype.forEach.call(surface.querySelectorAll("[data-tool]"), function (other) {
        other.classList.toggle("is-active", other === button);
      });
    });
  });

  global.DrawingEditor = {
    load: function (content) {
      var parsed = format.parse(content);
      strokes = parsed.strokes;
      backgroundColor = parsed.backgroundColor;
      changed = false;
      renderColours();
      paint();
    },
    reset: function () {
      strokes = [];
      backgroundColor = 0xFFFFFFFF;
      changed = false;
      paint();
    },
    content: function () {
      return format.serialize(strokes, backgroundColor, "");
    },
    isChanged: function () { return changed; },
    markSaved: function () { changed = false; }
  };
})(window);
