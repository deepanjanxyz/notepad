"""Write translations back into the repository, and validate them first.

Two rules keep diffs small and safe:

* existing entries are never rewritten, only new ones are appended;
* a translation that fails validation is dropped, never written.
"""

from __future__ import annotations

import textwrap
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from pathlib import Path

from . import common as c

# Google Play listing limits, in characters.
STORE_FIELDS = {
    "store_title": ("title.txt", 30),
    "store_short": ("short_description.txt", 80),
    "store_full": ("full_description.txt", 4000),
}

# English input: leave headroom for tokenisation and translated text expansion
# under the engines' input and generation limits.
STORE_CHUNK_CHARS = 160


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
        parser = ET.XMLParser(target=ET.TreeBuilder(insert_comments=True, insert_pis=True))
        document = ET.parse(path, parser=parser).getroot()
    else:
        document = ET.Element("resources")
    existing = {node.get("name"): node for node in document.findall("string-array")}

    count = 0
    for name, values in wanted.items():
        node = existing.get(name)
        items = node.findall("item") if node is not None else []
        if any(
            index not in values
            and (index >= len(items) or not "".join(items[index].itertext()).strip())
            for index in range(len(base_arrays[name]))
        ):
            continue

        if node is None:
            node = ET.SubElement(document, "string-array", name=name)
        for index, value in sorted(values.items()):
            # Parse the escaped value so ElementTree handles XML escaping on write.
            item = ET.fromstring(f"<item>{c.android_escape(value)}</item>")
            if index < len(items):
                item.tail = items[index].tail
                position = list(node).index(items[index])
                node.remove(items[index])
                node.insert(position, item)
            else:
                node.append(item)
        count += len(values)

    if count:
        path.parent.mkdir(parents=True, exist_ok=True)
        ET.indent(document, space="    ")
        ET.ElementTree(document).write(path, encoding="utf-8", xml_declaration=True)
        outcome.written[str(path.relative_to(root))] = count


def _store_chunks(text: str) -> list[list[str]]:
    """Split long lines while retaining the layout of the store listing."""
    return [
        textwrap.wrap(line, width=STORE_CHUNK_CHARS, break_on_hyphens=False)
        for line in text.strip().splitlines()
    ]


def _translate_text_file(
    root: Path,
    config: dict,
    locale: str,
    surface: str,
    source_text: str,
    engine_output: dict[str, str],
    outcome: Outcome,
) -> None:
    filename, limit = STORE_FIELDS[surface]
    store_code = locale
    for entry in (root / c.STORE_DIR).iterdir():
        if entry.is_dir() and c.primary(entry.name) == locale:
            store_code = entry.name
            break
    path = root / c.STORE_DIR / store_code / filename

    mapping = engine_output.get(locale, {})
    lines = []
    for chunks in _store_chunks(source_text):
        translated_chunks = []
        for chunk in chunks:
            result = mapping.get(chunk, "").strip()
            # A severely shortened chunk can indicate truncation. Measure in
            # bytes so compact scripts are less likely to be rejected.
            reason = validate(chunk, result)
            if not reason and len(chunk) >= 40 and len(result.encode("utf-8")) * 4 < len(chunk):
                reason = "translation chunk is implausibly short"
            if reason:
                outcome.rejected.append({"locale": locale, "key": filename, "reason": reason})
                return
            translated_chunks.append(result)
        lines.append(" ".join(translated_chunks))
    translated = "\n".join(lines)
    reason = validate(source_text, translated)
    if not reason and len(translated) > limit:
        reason = f"store listing exceeds {limit} characters"
    if reason:
        outcome.rejected.append({"locale": locale, "key": filename, "reason": reason})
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
        elif surface in STORE_FIELDS:
            filename, _ = STORE_FIELDS[surface]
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
        elif surface in STORE_FIELDS:
            filename, _ = STORE_FIELDS[surface]
            path = source_store / filename
            if path.exists():
                for chunks in _store_chunks(c.read_text(path)):
                    pairs.extend((locale, chunk) for chunk in chunks)
    return pairs
