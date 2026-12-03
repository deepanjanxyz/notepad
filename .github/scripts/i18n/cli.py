"""Command line entry point for the localisation automation.

    python -m i18n scan      --json report.json --markdown summary.md
    python -m i18n status    --markdown docs/i18n-status.md --badge docs/badges/i18n.svg
    python -m i18n label                  # prints pending | complete
    python -m i18n translate --engine stub --dry-run

Only `translate` ever loads a model.
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from . import apply as apply_mod
from . import common as c
from . import report as report_mod
from . import scan as scan_mod


def _print(text: str = "") -> None:
    print(text)


def cmd_scan(args: argparse.Namespace) -> int:
    root = c.repo_root()
    config = c.load_config(root)
    result = scan_mod.scan(root, config)
    if args.json:
        c.dump_json(Path(args.json), result)
    if args.markdown:
        Path(args.markdown).parent.mkdir(parents=True, exist_ok=True)
        Path(args.markdown).write_text(report_mod.pr_comment(result), encoding="utf-8")
    _print(report_mod.table(result))
    _print()
    _print(report_mod.summary_line(result))
    return 0


def cmd_status(args: argparse.Namespace) -> int:
    root = c.repo_root()
    config = c.load_config(root)
    result = scan_mod.scan(root, config)
    page = Path(args.markdown)
    page.parent.mkdir(parents=True, exist_ok=True)
    page.write_text(report_mod.status_page(result), encoding="utf-8")
    if args.badge:
        badge = Path(args.badge)
        badge.parent.mkdir(parents=True, exist_ok=True)
        badge.write_text(report_mod.badge_svg(result), encoding="utf-8")
    _print(report_mod.summary_line(result))
    return 0


def cmd_label(args: argparse.Namespace) -> int:
    root = c.repo_root()
    config = c.load_config(root)
    result = scan_mod.scan(root, config)
    print("complete" if result["totals"]["pending"] == 0 else "pending")
    return 0


def cmd_translate(args: argparse.Namespace) -> int:
    from . import engines

    root = c.repo_root()
    config = c.load_config(root)
    work = scan_mod.missing_work(root, config)
    if not work:
        _print("nothing to translate")
        c.dump_json(Path(args.result), {"changed": False, "written": {}, "rejected": []})
        return 0

    pairs = apply_mod.collect_sources(root, config, work)
    languages = sorted({locale for locale, _ in pairs})
    _print(f"{len(pairs)} unit(s) across {len(languages)} language(s): {', '.join(languages)}")

    if args.dry_run:
        c.dump_json(
            Path(args.result),
            {
                "changed": False,
                "units": len(pairs),
                "languages": languages,
                "written": {},
                "rejected": [],
                "dry_run": True,
            },
        )
        return 0

    output = engines.translate_all(config, pairs, force=args.engine)
    outcome = apply_mod.apply_work(root, config, work, output)

    for rejected in outcome.rejected[:20]:
        print(f"  skipped {rejected['locale']}/{rejected['key']}: {rejected['reason']}", file=sys.stderr)

    c.dump_json(
        Path(args.result),
        {
            "changed": outcome.changed,
            "units": len(pairs),
            "languages": languages,
            "written": outcome.written,
            "rejected": outcome.rejected,
        },
    )
    _print(f"wrote {sum(outcome.written.values())} unit(s) across {len(outcome.written)} file(s)")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="i18n")
    sub = parser.add_subparsers(dest="command", required=True)

    p = sub.add_parser("scan")
    p.add_argument("--json")
    p.add_argument("--markdown")
    p.set_defaults(func=cmd_scan)

    p = sub.add_parser("status")
    p.add_argument("--markdown", required=True)
    p.add_argument("--badge")
    p.set_defaults(func=cmd_status)

    p = sub.add_parser("label")
    p.set_defaults(func=cmd_label)

    p = sub.add_parser("translate")
    p.add_argument("--engine")
    p.add_argument("--dry-run", action="store_true")
    p.add_argument("--result", default="i18n-result.json")
    p.set_defaults(func=cmd_translate)

    args = parser.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
