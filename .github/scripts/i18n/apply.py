"""Write translations back into the repository, and validate them first.

Two rules keep diffs small and safe:

* existing entries are never rewritten, only new ones are appended;
* a translation that fails validation is dropped, never written.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from pathlib import Path

from . import common as c


@dataclass
class Outcome:
    written: dict[str, int] = field(default_factory=dict)
    rejected: list[dict] = field(default_factory=list)

    @property
    def changed(self) -> bool:
        return bool(self.written)


def validate(source: str, translated: str) -> str | None:
    """Return a reason when the translation must not be used."""
    if not translated or not translated.strip():
        return "empty translation"
    want = c.placeholders(source)
    got = c.placeholders(translated)
    if want != got:
        return f"placeholder mismatch: expected {want}, got {got}"
    if translated.count("<") != translated.count(">"):
        return "unbalanced angle brackets"
    if len(translated) > 4 * max(len(source), 24) + 80:
        return "translation is implausibly long"
    return None


def _translate_strings(
    root: Path,
    config: dict,
    locale: str,
    missing: list[str],
    base_strings: dict[str, str],
    engine_output: dict[str, str],
    outcome: Outcome,
) -> None:
    path = root / c.RES_DIR / f"values-{locale}" / "strings.xml"
    # A locale directory may exist under a longer code (zh-rCN). Resolve it.
    if not path.exists():
        for candidate in (root / c.RES_DIR).glob("values-*"):
            if candidate.is_dir() and c.primary(c.res_dir_to_code(candidate.name) or "") == locale:
                path = candidate / "strings.xml"
                break

    snippet = ""
    count = 0
    for name in missing:
        source = c.android_unescape(base_strings.get(name, ""))
        translated = engine_output.get(locale, {}).get(source)
        reason = validate(source, translated or "")
        if reason:
            outcome.rejected.append({"locale": locale, "key": name, "reason": reason})
            continue
        snippet += c.string_element(name, translated)
        count += 1

    if not snippet:
        return

    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        text = path.read_text(encoding="utf-8")
        if not text.rstrip().endswith("</resources>"):
            raise ValueError(f"{path} does not end with </resources>")
        path.write_text(c.insert_before_close(text, snippet), encoding="utf-8")
    else:
        path.write_text(
            '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + snippet + "</resources>\n",
            encoding="utf-8",
        )
    outcome.written[str(path.relative_to(root))] = count


def _translate_arrays(
    root: Path,
    config: dict,
    locale: str,
    missing: list[str],
    base_arrays: dict[str, list[str]],
    engine_output: dict[str, str],
    outcome: Outcome,
) -> None:
    wanted: dict[str, dict[int, str]] = {}
    for unit in missing:
        name, _, index = unit.partition("[")
        index = int(index.rstrip("]"))
        source = c.android_unescape(base_arrays[name][index])
        translated = engine_output.get(locale, {}).get(source)
        reason = validate(source, translated or "")
        if reason:
            outcome.rejected.append({"locale": locale, "key": unit, "reason": reason})
            continue
        wanted.setdefault(name, {})[index] = translated

    if not wanted:
        return

    path = root / c.RES_DIR / f"values-{locale}" / "arrays.xml"
    if not path.exists():
        for candidate in (root / c.RES_DIR).glob("values-*"):
            if candidate.is_dir() and c.primary(c.res_dir_to_code(candidate.name) or "") == locale:
                path = candidate / "arrays.xml"
                break

    if path.exists():
        existing = c.parse_arrays(path)
    else:
        existing = {}

    merged: dict[str, list[str]] = {}
    for name, items in base_arrays.items():
        current = [c.android_unescape(x) for x in existing.get(name, [])]
        current += [""] * (len(items) - len(current))
        for index, value in wanted.get(name, {}).items():
            current[index] = value
        merged[name] = current

    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(c.arrays_document(merged), encoding="utf-8")
    outcome.written[str(path.relative_to(root))] = sum(len(v) for v in wanted.values())


def _translate_text_file(
    root: Path,
    config: dict,
    locale: str,
    surface: str,
    source_text: str,
    engine_output: dict[str, str],
    outcome: Outcome,
) -> None:
    filename = {
        "store_title": "title.txt",
        "store_short": "short_description.txt",
        "store_full": "full_description.txt",
    }[surface]
    store_code = locale
    for entry in (root / c.STORE_DIR).iterdir():
        if entry.is_dir() and c.primary(entry.name) == locale:
            store_code = entry.name
            break
    path = root / c.STORE_DIR / store_code / filename

    translated = engine_output.get(locale, {}).get(source_text.strip())
    if not translated:
        outcome.rejected.append({"locale": locale, "key": filename, "reason": "no output"})
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(translated.rstrip() + "\n", encoding="utf-8")
    outcome.written[str(path.relative_to(root))] = 1


def apply_work(root: Path, config: dict, work: list[dict], engine_output: dict[str, str]) -> Outcome:
    outcome = Outcome()
    base_strings = c.parse_strings(root / c.RES_DIR / "values" / "strings.xml")
    arrays_path = root / c.RES_DIR / "values" / "arrays.xml"
    base_arrays = c.parse_arrays(arrays_path) if arrays_path.exists() else {}
    keep = config.get("translatable_arrays") or []
    base_arrays = {k: v for k, v in base_arrays.items() if k in keep}

    source_store = c.source_store_dir(root, config)

    for item in work:
        locale = item["locale"]
        surface = item["surface"]
        if surface == "strings":
            _translate_strings(
                root, config, locale, item["missing"], base_strings, engine_output, outcome
            )
        elif surface == "arrays":
            _translate_arrays(
                root, config, locale, item["missing"], base_arrays, engine_output, outcome
            )
        elif surface in ("store_title", "store_short", "store_full"):
            filename = {
                "store_title": "title.txt",
                "store_short": "short_description.txt",
                "store_full": "full_description.txt",
            }[surface]
            source_path = source_store / filename
            if not source_path.exists():
                continue
            _translate_text_file(
                root, config, locale, surface, c.read_text(source_path).strip(), engine_output, outcome
            )
    return outcome


def collect_sources(root: Path, config: dict, work: list[dict]) -> list[tuple[str, str]]:
    """(locale, english text) for every unit that needs translating."""
    base_strings = c.parse_strings(root / c.RES_DIR / "values" / "strings.xml")
    arrays_path = root / c.RES_DIR / "values" / "arrays.xml"
    base_arrays = c.parse_arrays(arrays_path) if arrays_path.exists() else {}
    keep = config.get("translatable_arrays") or []
    base_arrays = {k: v for k, v in base_arrays.items() if k in keep}
    source_store = c.source_store_dir(root, config)

    pairs: list[tuple[str, str]] = []
    for item in work:
        locale, surface = item["locale"], item["surface"]
        if surface == "strings":
            for name in item["missing"]:
                text = c.android_unescape(base_strings.get(name, ""))
                if text.strip():
                    pairs.append((locale, text))
        elif surface == "arrays":
            for unit in item["missing"]:
                name, _, index = unit.partition("[")
                text = c.android_unescape(base_arrays[name][int(index.rstrip("]"))])
                if text.strip():
                    pairs.append((locale, text))
        elif surface in ("store_title", "store_short", "store_full"):
            filename = {
                "store_title": "title.txt",
                "store_short": "short_description.txt",
                "store_full": "full_description.txt",
            }[surface]
            path = source_store / filename
            if path.exists():
                pairs.append((locale, c.read_text(path).strip()))
    return pairs
