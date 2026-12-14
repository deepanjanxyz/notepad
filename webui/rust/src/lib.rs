//! The browser workspace for Elite Memo Pro, compiled to WebAssembly.
//!
//! Everything that holds state or decides something lives here: the note list, search, sort,
//! filters, the editor draft, the colour palette, and the `[DRAWING_V1]` serialiser that the
//! Android app reads. The JavaScript that remains only wires DOM events and does `fetch`.

use serde::{Deserialize, Serialize};
use wasm_bindgen::prelude::*;
use wasm_bindgen::JsCast;
use web_sys::{CanvasRenderingContext2d, HtmlCanvasElement};

const DRAWING_PREFIX: &str = "[DRAWING_V1]";
const TEXT_SEPARATOR: &str = "\n---KEEP_TEXT_BODY---\n";

pub const COLOUR_NAMES: [&str; 12] = [
    "Default", "Red", "Terracotta", "Mustard", "Olive", "Teal", "Brown", "Blue", "Purple",
    "Indigo", "Berry", "Slate",
];

pub const COLOUR_HEX: [&str; 12] = [
    "", "#85222E", "#803926", "#8A5E19", "#2C5535", "#146252", "#4C3529", "#1F4C68", "#4B2354",
    "#232B5C", "#4A1E36", "#2C3440",
];

const DRAW_COLOURS: [u32; 12] = [
    0xFF1B1B1F, 0xFFEA4335, 0xFFFBBC04, 0xFF34A853, 0xFF00B0FF, 0xFFAB47BC, 0xFF8D6E63, 0xFFFFFFFF,
    0xFF1565C0, 0xFF6A1B9A, 0xFFC2185B, 0xFF558B2F,
];

#[derive(Clone, Deserialize, Serialize, Default)]
pub struct Note {
    #[serde(default)]
    pub id: String,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub preview: String,
    #[serde(default)]
    pub label: String,
    #[serde(default, rename = "updatedAt")]
    pub updated_at: f64,
    #[serde(default, rename = "colorIndex")]
    pub color_index: i32,
    #[serde(default)]
    pub pinned: bool,
    #[serde(default)]
    pub archived: bool,
    #[serde(default)]
    pub tags: String,
}

#[derive(Clone, Copy, PartialEq)]
pub enum Sort {
    Updated,
    Created,
    Title,
}

#[derive(Clone, Copy, PartialEq)]
pub enum Filter {
    All,
    Pinned,
    Archived,
}

#[derive(Clone, Default)]
pub struct Stroke {
    pub points: Vec<(f32, f32)>,
    pub color: u32,
    pub width: f32,
    pub alpha: f32,
    pub highlighter: bool,
}

#[wasm_bindgen]
pub struct WebApp {
    notes: Vec<Note>,
    query: String,
    sort: Sort,
    filter: Filter,
    current: Option<Note>,
    colour: i32,
    tags: Vec<String>,
    drawing: bool,
    strokes: Vec<Stroke>,
    active: Option<usize>,
    draw_colour: u32,
    draw_highlighter: bool,
}

impl Default for WebApp {
    fn default() -> Self {
        Self {
            notes: Vec::new(),
            query: String::new(),
            sort: Sort::Updated,
            filter: Filter::All,
            current: None,
            colour: 0,
            tags: Vec::new(),
            drawing: false,
            strokes: Vec::new(),
            active: None,
            draw_colour: DRAW_COLOURS[0],
            draw_highlighter: false,
        }
    }
}

#[wasm_bindgen]
impl WebApp {
    #[wasm_bindgen(constructor)]
    pub fn new() -> WebApp {
        console_error_panic_hook::set_once();
        WebApp::default()
    }

    /// Replaces the snapshot; returns how many notes are visible.
    pub fn set_notes(&mut self, json: &str) -> usize {
        self.notes = serde_json::from_str::<Vec<Note>>(json).unwrap_or_default();
        self.visible().len()
    }

    pub fn set_query(&mut self, query: &str) -> usize {
        self.query = query.to_lowercase();
        self.visible().len()
    }

    pub fn set_sort(&mut self, sort: &str) {
        self.sort = match sort {
            "created" => Sort::Created,
            "title" => Sort::Title,
            _ => Sort::Updated,
        };
    }

    pub fn set_filter(&mut self, filter: &str) {
        self.filter = match filter {
            "pinned" => Filter::Pinned,
            "archived" => Filter::Archived,
            _ => Filter::All,
        };
    }

    /// The colour index of the note open in the editor, so the swatch row can reflect it.
    pub fn colour(&self) -> i32 {
        self.colour
    }

    /// The open note's tags as a comma separated list, for the tag chips.
    pub fn tags_csv(&self) -> String {
        self.tags.join(",")
    }

    /// Whether the open note is pinned, used by the overflow menu.
    pub fn pinned(&self) -> bool {
        self.current.as_ref().map(|note| note.pinned).unwrap_or(false)
    }

    /// Replaces the editor's tags; the glue keeps its chip list in step with this.
    pub fn set_tags_csv(&mut self, csv: &str) {
        self.tags = csv
            .split(',')
            .map(str::trim)
            .filter(|tag| !tag.is_empty())
            .map(str::to_string)
            .collect();
    }

    /// HTML for the visible rows. Text is escaped here, so the glue never builds markup.
    pub fn render_list(&self) -> String {
        let mut html = String::new();
        for note in self.visible() {
            html.push_str("<li><button type=\"button\" class=\"note-row\" data-id=\"");
            html.push_str(&escape(&note.id));
            html.push('"');
            if let Some(current) = &self.current {
                if current.id == note.id {
                    html.push_str(" aria-current=\"true\"");
                }
            }
            html.push('>');
            html.push_str("<span class=\"note-row-title\">");
            if note.color_index > 0 {
                let hex = COLOUR_HEX
                    .get(note.color_index as usize)
                    .copied()
                    .unwrap_or("");
                html.push_str("<span class=\"note-row-dot\" style=\"background:");
                html.push_str(hex);
                html.push_str("\"></span>");
            }
            if note.pinned {
                html.push_str("<span class=\"badge\">pin</span>");
            }
            html.push_str(&escape(if note.title.is_empty() {
                "Untitled"
            } else {
                &note.title
            }));
            html.push_str("</span>");
            html.push_str("<span class=\"note-row-meta\">");
            html.push_str(&escape(&note.label));
            html.push_str("</span>");
            if !note.preview.is_empty() {
                html.push_str("<span class=\"note-row-preview\">");
                html.push_str(&escape(&note.preview));
                html.push_str("</span>");
            }
            html.push_str("</button></li>");
        }
        html
    }

    /// Loads a note into the editor; returns true when it is a drawing.
    pub fn open(&mut self, id: &str) -> bool {
        let Some(note) = self.notes.iter().find(|note| note.id == id).cloned() else {
            return false;
        };
        self.tags = note
            .tags
            .split(',')
            .map(str::trim)
            .filter(|tag| !tag.is_empty())
            .map(str::to_string)
            .collect();
        self.colour = note.color_index;
        self.drawing = is_drawing(&note.preview);
        self.current = Some(note);
        self.drawing
    }

    pub fn start_note(&mut self) {
        self.current = Some(Note::default());
        self.tags.clear();
        self.colour = 0;
        self.drawing = false;
        self.strokes.clear();
    }

    pub fn start_drawing(&mut self) {
        self.current = Some(Note::default());
        self.tags.clear();
        self.colour = 0;
        self.drawing = true;
        self.strokes.clear();
    }

    pub fn set_colour(&mut self, index: i32) {
        self.colour = index;
    }

    pub fn add_tag(&mut self, tag: &str) -> String {
        let value = tag.trim().to_string();
        if !value.is_empty() && !self.tags.contains(&value) {
            self.tags.push(value);
        }
        self.tags.join(",")
    }

    pub fn remove_tag(&mut self, tag: &str) -> String {
        self.tags.retain(|value| value != tag);
        self.tags.join(",")
    }

    /// The JSON body sent to the companion for a save.
    /// Binds the id the server gave a new note to the one being edited.
    ///
    /// The page cannot reopen the note when the user keeps typing through the save, so
    /// without this the editor would still think the note is unsaved and the next save
    /// would insert a second copy of it.
    pub fn bind_saved(&mut self, id: &str) {
        let mut note = self.current.clone().unwrap_or_default();
        note.id = id.to_string();
        self.current = Some(note);
    }

    pub fn save_payload(&self, title: &str, text: &str) -> String {
        let content = if self.drawing {
            serialize_drawing(&self.strokes, 0xFFFFFFFF, "")
        } else {
            text.to_string()
        };
        let note = serde_json::json!({
            "action": "save",
            "id": self.current.as_ref().map(|n| n.id.clone()).unwrap_or_else(|| "0".into()),
            "title": title,
            "content": content,
            "colorIndex": self.colour,
            "tags": self.tags,
            "pinned": self.current.as_ref().map(|n| n.pinned).unwrap_or(false),
        });
        note.to_string()
    }

    pub fn is_drawing(&self) -> bool {
        self.drawing
    }

    pub fn begin_stroke(&mut self, x: f32, y: f32) {
        self.active = Some(self.strokes.len());
        self.strokes.push(Stroke {
            points: vec![(x, y)],
            color: self.draw_colour,
            width: if self.draw_highlighter { 22.0 } else { 5.0 },
            alpha: if self.draw_highlighter { 0.35 } else { 1.0 },
            highlighter: self.draw_highlighter,
        });
    }

    pub fn extend_stroke(&mut self, x: f32, y: f32) {
        if let Some(index) = self.active {
            if let Some(stroke) = self.strokes.get_mut(index) {
                stroke.points.push((x, y));
            }
        }
    }

    pub fn end_stroke(&mut self) {
        self.active = None;
    }

    pub fn set_draw_colour(&mut self, index: usize) {
        if let Some(value) = DRAW_COLOURS.get(index) {
            self.draw_colour = *value;
            self.draw_highlighter = false;
        }
    }

    pub fn set_highlighter(&mut self, on: bool) {
        self.draw_highlighter = on;
    }

    pub fn clear_drawing(&mut self) {
        self.strokes.clear();
    }

    pub fn paint(&self, canvas: HtmlCanvasElement) {
        let Ok(Some(value)) = canvas.get_context("2d") else {
            return;
        };
        let Ok(context) = value.dyn_into::<CanvasRenderingContext2d>() else {
            return;
        };
        let width = canvas.width() as f64;
        let height = canvas.height() as f64;
        context.set_fill_style_str("#ffffff");
        context.fill_rect(0.0, 0.0, width, height);
        context.set_line_cap("round");
        context.set_line_join("round");
        for stroke in &self.strokes {
            context.set_stroke_style_str(&rgba(stroke.color, stroke.alpha));
            context.set_line_width(stroke.width as f64);
            context.begin_path();
            for (index, (x, y)) in stroke.points.iter().enumerate() {
                if index == 0 {
                    context.move_to(*x as f64, *y as f64);
                } else {
                    context.line_to(*x as f64, *y as f64);
                }
            }
            context.stroke();
        }
    }

    pub fn drawing_content(&self) -> String {
        serialize_drawing(&self.strokes, 0xFFFFFFFF, "")
    }
}

impl WebApp {
    fn visible(&self) -> Vec<&Note> {
        let mut rows: Vec<&Note> = self
            .notes
            .iter()
            .filter(|note| match self.filter {
                Filter::All => !note.archived,
                Filter::Pinned => note.pinned && !note.archived,
                Filter::Archived => note.archived,
            })
            .filter(|note| {
                if self.query.is_empty() {
                    return true;
                }
                let haystack = format!("{} {} {}", note.title, note.preview, note.label)
                    .to_lowercase();
                haystack.contains(&self.query)
            })
            .collect();
        match self.sort {
            Sort::Title => rows.sort_by(|a, b| a.title.cmp(&b.title)),
            Sort::Created => rows.sort_by(|a, b| b.updated_at.total_cmp(&a.updated_at)),
            Sort::Updated => rows.sort_by(|a, b| b.updated_at.total_cmp(&a.updated_at)),
        }
        rows
    }
}

fn is_drawing(content: &str) -> bool {
    content.starts_with(DRAWING_PREFIX)
}

fn escape(value: &str) -> String {
    let mut out = String::with_capacity(value.len());
    for ch in value.chars() {
        match ch {
            '&' => out.push_str("&amp;"),
            '<' => out.push_str("&lt;"),
            '>' => out.push_str("&gt;"),
            '"' => out.push_str("&quot;"),
            '\'' => out.push_str("&#39;"),
            _ => out.push(ch),
        }
    }
    out
}

fn rgba(color: u32, alpha: f32) -> String {
    let r = (color >> 16) & 0xFF;
    let g = (color >> 8) & 0xFF;
    let b = color & 0xFF;
    format!("rgba({r},{g},{b},{alpha})")
}

fn serialize_drawing(strokes: &[Stroke], background: u32, text: &str) -> String {
    let mut out = String::new();
    out.push_str(DRAWING_PREFIX);
    out.push('\n');
    out.push_str(&format!("BG:{background:x}\n"));
    for stroke in strokes {
        if stroke.points.is_empty() {
            continue;
        }
        out.push_str(&format!(
            "S:{:x},{:.1},{:.2},{}:",
            stroke.color,
            stroke.width,
            stroke.alpha,
            if stroke.highlighter { 1 } else { 0 }
        ));
        let points: Vec<String> = stroke
            .points
            .iter()
            .map(|(x, y)| format!("{x:.1},{y:.1}"))
            .collect();
        out.push_str(&points.join(";"));
        out.push('\n');
    }
    if text.is_empty() {
        out
    } else {
        format!("{out}{TEXT_SEPARATOR}{text}")
    }
}

/// Reads a stored drawing back into strokes; used when a drawing is opened.
pub fn parse_drawing(content: &str) -> Vec<Stroke> {
    let mut strokes = Vec::new();
    let part = content.split(TEXT_SEPARATOR).next().unwrap_or("");
    for line in part.lines() {
        let line = line.trim();
        let Some(rest) = line.strip_prefix("S:") else {
            continue;
        };
        let Some((meta, points)) = rest.split_once(':') else {
            continue;
        };
        let fields: Vec<&str> = meta.split(',').collect();
        let color = u32::from_str_radix(fields.first().copied().unwrap_or("ff000000"), 16)
            .unwrap_or(0xFF000000);
        let width = fields.get(1).and_then(|v| v.parse().ok()).unwrap_or(5.0);
        let alpha = fields.get(2).and_then(|v| v.parse().ok()).unwrap_or(1.0);
        let highlighter = fields.get(3).copied() == Some("1");
        let points: Vec<(f32, f32)> = points
            .split(';')
            .filter_map(|pair| {
                let mut coords = pair.split(',');
                let x = coords.next()?.parse().ok()?;
                let y = coords.next()?.parse().ok()?;
                Some((x, y))
            })
            .collect();
        if !points.is_empty() {
            strokes.push(Stroke {
                points,
                color,
                width,
                alpha,
                highlighter,
            });
        }
    }
    strokes
}

#[wasm_bindgen]
pub fn load_drawing(app: &mut WebApp, content: &str) {
    app.strokes = parse_drawing(content);
    app.drawing = true;
}
