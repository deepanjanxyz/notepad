"""Coverage scan: what is translated, what is missing, in which file.

Model-free. Output is a JSON document that report.py renders and
translate.py consumes.
"""

from __future__ import annotations

from pathlib import Path

from . import common as c


def _base_strings(root: Path, config: dict) -> dict[str, str]:
    return c.parse_strings(root / c.RES_DIR / "values" / "strings.xml")


def _base_arrays(root: Path, config: dict) -> dict[str, list[str]]:
    path = root / c.RES_DIR / "values" / "arrays.xml"
    if not path.exists():
        return {}
    arrays = c.parse_arrays(path)
    keep = config.get("translatable_arrays") or []
    return {name: arrays[name] for name in keep if name in arrays}


def _string_units(base: dict[str, str], config: dict) -> list[str]:
    skip = set(config.get("do_not_translate") or [])
    return [name for name in base if name not in skip]


def _array_units(base_arrays: dict[str, list[str]]) -> list[str]:
    return [f"{name}[{i}]" for name, items in base_arrays.items() for i in range(len(items))]


def scan(root: Path | None = None, config: dict | None = None) -> dict:
    root = root or c.repo_root()
    config = config or c.load_config(root)

    base_strings = _base_strings(root, config)
    base_arrays = _base_arrays(root, config)
    string_units = _string_units(base_strings, config)
    array_units = _array_units(base_arrays)

    locales = c.discover(root, config)
    languages: dict[str, dict] = {}

    for key, loc in locales.items():
        surfaces: dict[str, c.Surface] = {}

        # --- android strings -------------------------------------------------
        path = (loc.res_dir / "strings.xml") if loc.res_dir else None
        surface = c.Surface(
            key="strings",
            label="UI strings",
            expected=len(string_units),
            applicable=loc.res_dir is not None,
            path=str(path.relative_to(root)) if path else "",
        )
        if path and path.exists():
            have = c.parse_strings(path)
            surface.missing = [name for name in string_units if not have.get(name, "").strip()]
            surface.present = surface.expected - len(surface.missing)
        else:
            surface.missing = list(string_units)
        surfaces["strings"] = surface

        # --- android arrays --------------------------------------------------
        path = (loc.res_dir / "arrays.xml") if loc.res_dir else None
        surface = c.Surface(
            key="arrays",
            label="Arrays",
            expected=len(array_units),
            applicable=loc.res_dir is not None and bool(array_units),
            path=str(path.relative_to(root)) if path else "",
        )
        if path and path.exists():
            have = c.parse_arrays(path)
            missing = []
            for name, items in base_arrays.items():
                translated = have.get(name) or []
                for i in range(len(items)):
                    if i >= len(translated) or not str(translated[i]).strip():
                        missing.append(f"{name}[{i}]")
            surface.missing = missing
            surface.present = surface.expected - len(missing)
        else:
            surface.missing = list(array_units)
        surfaces["arrays"] = surface

        # --- fastlane --------------------------------------------------------
        for fname, key_name, label in (
            ("title.txt", "store_title", "Store title"),
            ("short_description.txt", "store_short", "Short description"),
            ("full_description.txt", "store_full", "Full description"),
        ):
            path = (loc.store_dir / fname) if loc.store_dir else None
            surface = c.Surface(
                key=key_name,
                label=label,
                expected=1,
                applicable=loc.store_dir is not None,
                path=str(path.relative_to(root)) if path else "",
            )
            if path and path.exists() and c.read_text(path).strip():
                surface.present = 1
            else:
                surface.missing = [fname]
            surfaces[key_name] = surface

        applicable = [s for s in surfaces.values() if s.applicable]
        expected = sum(s.expected for s in applicable)
        present = sum(s.present for s in applicable)
        percent = round(100.0 * present / expected, 1) if expected else 100.0

        languages[key] = {
            "name": loc.name,
            "res_code": loc.res_code,
            "store_code": loc.store_code,
            "percent": percent,
            "complete": all(s.complete for s in applicable),
            "surfaces": {k: v.as_dict() for k, v in surfaces.items()},
        }

    total_expected = sum(
        s["expected"] for lang in languages.values() for s in lang["surfaces"].values() if s["applicable"]
    )
    total_present = sum(
        s["present"] for lang in languages.values() for s in lang["surfaces"].values() if s["applicable"]
    )

    return {
        "base": {
            "strings": len(string_units),
            "arrays": len(array_units),
            "surfaces": {
                "strings": len(string_units),
                "arrays": len(array_units),
                "store_title": 1,
                "store_short": 1,
                "store_full": 1,
            },
        },
        "languages": languages,
        "totals": {
            "languages": len(languages),
            "complete": sum(1 for lang in languages.values() if lang["complete"]),
            "pending": sum(1 for lang in languages.values() if not lang["complete"]),
            "units_expected": total_expected,
            "units_present": total_present,
            "percent": round(100.0 * total_present / total_expected, 1) if total_expected else 100.0,
        },
    }


def missing_work(root: Path | None = None, config: dict | None = None) -> list[dict]:
    """Flat list of everything still to translate, ready for translate.py."""
    root = root or c.repo_root()
    config = config or c.load_config(root)
    report = scan(root, config)
    fill_partial = config.get("complete_partial_locales", True)
    work = []
    for key, lang in sorted(report["languages"].items()):
        if not lang["complete"]:
            if not fill_partial and any(
                surface["present"] for surface in lang["surfaces"].values() if surface["applicable"]
            ):
                # A locale that has some strings but is incomplete was left that
                # way on purpose; only locales with nothing in them are filled.
                continue
            for surface_key, surface in lang["surfaces"].items():
                if surface["applicable"] and surface["missing"]:
                    work.append(
                        {
                            "locale": key,
                            "surface": surface_key,
                            "path": surface["path"],
                            "missing": surface["missing"],
                        }
                    )
    return work
