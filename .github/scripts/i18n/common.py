"""Shared helpers for the localisation automation.

Everything in this module is deterministic and model-free: it reads the
repository, never the network.
"""

from __future__ import annotations

import json
import os
import re
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from pathlib import Path

try:
    import yaml
except ImportError:  # pragma: no cover - reported clearly instead of crashing
    sys.exit("PyYAML is required: pip install pyyaml")


RES_DIR = "app/src/main/res"
STORE_DIR = "fastlane/metadata/android"


# --------------------------------------------------------------------------
# repository layout
# --------------------------------------------------------------------------

def repo_root() -> Path:
    env = os.environ.get("REPO_ROOT")
    if env:
        return Path(env).resolve()
    return Path(__file__).resolve().parents[3]


def load_config(root: Path | None = None) -> dict:
    root = root or repo_root()
    with open(root / ".github" / "i18n.yml", encoding="utf-8") as fh:
        return yaml.safe_load(fh) or {}


# --------------------------------------------------------------------------
# locale codes
# --------------------------------------------------------------------------

# values-zh-rCN -> zh-CN, values-b+sr+Latn -> sr-Latn, values-bn -> bn
# "car" alone is the Android car UI mode, not a language.
_RES_RE = re.compile(
    r"values-(?P<code>(?!car$)[a-z]{2,3}(?:-r(?:[A-Z]{2}|[0-9]{3}))?"
    r"|b\+[A-Za-z]{2,3}(?:\+[A-Za-z]{4})?(?:\+(?:[A-Za-z]{2}|[0-9]{3}))?"
    r"(?:\+(?:[A-Za-z0-9]{5,8}|[0-9][A-Za-z0-9]{3}))*)"
)


def res_dir_to_code(dirname: str) -> str | None:
    m = _RES_RE.fullmatch(dirname)
    if not m:
        return None
    code = m.group("code")
    if code.startswith("b+"):
        return code[2:].replace("+", "-")
    code = code.replace("-r", "-")
    return code


def primary(code: str) -> str:
    """The language subtag used as the row key: zh-CN -> zh, bn-IN -> bn."""
    return code.split("-")[0].lower()


@dataclass
class Locale:
    key: str
    name: str
    res_code: str | None = None
    store_code: str | None = None
    res_dir: Path | None = None
    store_dir: Path | None = None

    @property
    def label(self) -> str:
        code = self.store_code or self.res_code or self.key
        return f"{self.name} `{code}`" if self.name != self.key else f"`{code}`"


def discover(root: Path, config: dict) -> dict[str, Locale]:
    """Find every locale present on disk. No hardcoded language list."""
    known = config.get("languages") or {}
    found: dict[str, Locale] = {}

    res_root = root / RES_DIR
    if res_root.is_dir():
        for entry in sorted(res_root.iterdir()):
            if not entry.is_dir():
                continue
            code = res_dir_to_code(entry.name)
            if code is None:
                continue
            key = primary(code)
            loc = found.setdefault(
                key, Locale(key=key, name=(known.get(key) or {}).get("name", key))
            )
            loc.res_code = code
            loc.res_dir = entry

    store_root = root / STORE_DIR
    if store_root.is_dir():
        for entry in sorted(store_root.iterdir()):
            if not entry.is_dir():
                continue
            key = primary(entry.name)
            if key == primary(config.get("source_locale", "en")):
                continue
            loc = found.setdefault(
                key, Locale(key=key, name=(known.get(key) or {}).get("name", key))
            )
            loc.store_code = entry.name
            loc.store_dir = entry

    return found


def source_store_dir(root: Path, config: dict) -> Path:
    return root / STORE_DIR / f"{config.get('source_locale', 'en')}-US"


# --------------------------------------------------------------------------
# android string resources
# --------------------------------------------------------------------------

_ANDROID_ESCAPES = (("\\'", "'"), ('\\"', '"'), ("\\n", "\n"), ("\\t", "\t"))


def android_unescape(text: str) -> str:
    for src, dst in _ANDROID_ESCAPES:
        text = text.replace(src, dst)
    return text


def android_escape(text: str) -> str:
    text = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    text = text.replace("\\", "\\\\")
    text = text.replace("'", "\\'").replace('"', '\\"')
    text = text.replace("\n", "\\n").replace("\t", "\\t")
    return text


PLACEHOLDER_RE = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]")


def placeholders(text: str) -> list[str]:
    """Format specifiers in a string, normalised so %1$s == %s for comparison."""
    out = []
    for match in PLACEHOLDER_RE.findall(text):
        if match == "%%":
            continue
        out.append(re.sub(r"^%\d+\$", "%", match))
    return sorted(out)


def parse_strings(path: Path) -> dict[str, str]:
    """name -> raw (still escaped) value, in file order."""
    tree = ET.parse(path)
    out: dict[str, str] = {}
    for node in tree.getroot().iter("string"):
        name = node.get("name")
        if name:
            out[name] = "".join(node.itertext())
    return out


def parse_arrays(path: Path) -> dict[str, list[str]]:
    tree = ET.parse(path)
    out: dict[str, list[str]] = {}
    for node in tree.getroot().iter("string-array"):
        name = node.get("name")
        if name:
            out[name] = ["".join(item.itertext()) for item in node.iter("item")]
    return out


def insert_before_close(text: str, snippet: str) -> str:
    """Append to a resource file without reformatting anything already there."""
    idx = text.rfind("</resources>")
    if idx == -1:
        raise ValueError("not a <resources> document")
    head = text[:idx].rstrip()
    return f"{head}\n{snippet}</resources>\n"


def string_element(name: str, value: str, indent: str = "    ") -> str:
    return f'{indent}<string name="{name}">{android_escape(value)}</string>\n'


def arrays_document(arrays: dict[str, list[str]]) -> str:
    lines = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
    for name, items in arrays.items():
        lines.append(f'    <string-array name="{name}">')
        for item in items:
            lines.append(f"        <item>{android_escape(item)}</item>")
        lines.append("    </string-array>")
    lines.append("</resources>")
    return "\n".join(lines) + "\n"


# --------------------------------------------------------------------------
# plain text resources (fastlane)
# --------------------------------------------------------------------------

def read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def is_translatable_file(path: Path) -> bool:
    return path.suffix == ".txt"


# --------------------------------------------------------------------------
# reporting helpers
# --------------------------------------------------------------------------

def dump_json(path: Path, payload: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def load_json(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


@dataclass
class Surface:
    key: str
    label: str
    expected: int = 0
    present: int = 0
    missing: list[str] = field(default_factory=list)
    applicable: bool = True
    path: str = ""

    @property
    def complete(self) -> bool:
        return self.applicable and self.present >= self.expected

    def as_dict(self) -> dict:
        return {
            "label": self.label,
            "expected": self.expected,
            "present": self.present,
            "missing": self.missing,
            "applicable": self.applicable,
            "path": self.path,
            "complete": self.complete,
        }
