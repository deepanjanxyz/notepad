"""Render a scan report as markdown for PR comments, job summaries and the
status page. Model-free and deterministic.
"""

from __future__ import annotations

from . import common as c

SURFACE_ORDER = ["strings", "arrays", "store_title", "store_short", "store_full"]
SHORT = {
    "strings": "UI",
    "arrays": "Arrays",
    "store_title": "Title",
    "store_short": "Short",
    "store_full": "Full",
}


def _cell(surface: dict) -> str:
    if not surface["applicable"]:
        return "—"
    if surface["complete"]:
        return f"{surface['present']}/{surface['expected']} ✓"
    return f"{surface['present']}/{surface['expected']}"


def table(report: dict) -> str:
    header = "| Language | " + " | ".join(SHORT[k] for k in SURFACE_ORDER) + " | Overall |"
    sep = "|---" * (len(SURFACE_ORDER) + 2) + "|"
    lines = [header, sep]
    for key, lang in sorted(report["languages"].items(), key=lambda kv: (kv[1]["percent"], kv[0])):
        cells = [_cell(lang["surfaces"].get(k, {"applicable": False})) for k in SURFACE_ORDER]
        mark = "" if lang["complete"] else " ⏳"
        lines.append(f"| {lang['name']} `{key}` | " + " | ".join(cells) + f" | {lang['percent']}%{mark} |")
    totals = report["totals"]
    lines.append(
        f"| **{totals['languages']} languages** | | | | | | "
        f"**{totals['complete']}/{totals['languages']} complete** |"
    )
    return "\n".join(lines)


def pending_files(report: dict, limit: int = 40) -> str:
    """Every file that still needs work, as a checklist."""
    rows = []
    for key, lang in sorted(report["languages"].items()):
        for surface_key in SURFACE_ORDER:
            surface = lang["surfaces"].get(surface_key)
            if not surface or not surface["applicable"] or surface["complete"]:
                continue
            count = len(surface["missing"])
            rows.append(f"- `{surface['path'] or '(missing)'}` — {count} item(s) missing")
    if not rows:
        return "_Everything is translated._"
    if len(rows) > limit:
        rows = rows[:limit] + [f"- …and {len(rows) - limit} more file(s)"]
    return "\n".join(rows)


def summary_line(report: dict) -> str:
    t = report["totals"]
    with_ui = sum(
        1 for lang in report["languages"].values()
        if lang["surfaces"].get("strings", {}).get("applicable")
        and lang["surfaces"].get("strings", {}).get("present", 0) > 0
    )
    return (
        f"**{t['complete']}/{t['languages']} languages complete** "
        f"({t['units_present']}/{t['units_expected']} units, {t['percent']}%); "
        f"in-app text is translated for {with_ui} of them"
    )


def badge_svg(report: dict) -> str:
    t = report["totals"]
    complete = t["complete"] == t["languages"]
    colour = "#2EA043" if complete else "#E9962A"
    text = f"{t['complete']}/{t['languages']} complete"
    left = "i18n"
    return f"""<svg xmlns="http://www.w3.org/2000/svg" width="190" height="20" role="img" aria-label="{left}: {text}">
  <title>{left}: {text}</title>
  <linearGradient id="s" x2="0" y2="100%">
    <stop offset="0" stop-color="#bbb" stop-opacity=".1"/>
    <stop offset="1" stop-opacity=".1"/>
  </linearGradient>
  <rect width="60" height="20" fill="#555" rx="3"/>
  <rect x="60" width="130" height="20" fill="{colour}" rx="3"/>
  <rect width="190" height="20" fill="url(#s)" rx="3"/>
  <g fill="#fff" text-anchor="middle" font-family="Verdana,Geneva,DejaVu Sans,sans-serif" font-size="11">
    <text x="30" y="14">{left}</text>
    <text x="125" y="14">{text}</text>
  </g>
</svg>
"""


def status_page(report: dict) -> str:
    lines = [
        "# Localisation status",
        "",
        "_Generated automatically. Do not edit by hand._",
        "",
        summary_line(report),
        "",
        table(report),
        "",
        "## Files still needing translation",
        "",
        pending_files(report),
        "",
        "`—` means that language has no directory for that surface, so it is not counted.",
        "",
    ]
    return "\n".join(lines)


def pr_comment(report: dict, pr_number: int | None = None, planned: dict | None = None) -> str:
    parts = ["<!-- i18n-status -->", summary_line(report), "", table(report)]
    if planned:
        parts += [
            "",
            f"Translating **{planned['units']} unit(s)** across **{planned['languages']} language(s)**.",
        ]
    parts += ["", "## Still missing", "", pending_files(report)]
    if pr_number:
        parts += ["", f"_Updated by the localisation bot for #{pr_number}._"]
    return "\n".join(parts)
