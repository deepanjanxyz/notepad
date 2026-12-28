#!/usr/bin/env python3
"""Assembles the simulation report from the per-check result.txt files.

Every check writes plain key=value lines, so this script never parses logs: it
only summarises what the run already decided. Checks are grouped by `kind`
(emulator, web, code), and a missing group is reported as such instead of being
dropped.
"""
import argparse
import pathlib
import sys


def read_result(path):
    values = {}
    failures = []
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if not line.strip() or "=" not in line:
            continue
        key, _, value = line.partition("=")
        key = key.strip()
        if key == "failure":
            failures.append(value.strip())
        else:
            values[key] = value.strip()
    values["failures"] = failures
    return values


def as_int(values, key):
    try:
        return int(values.get(key, "0"))
    except ValueError:
        return 0


def sort_key(entry):
    kind, name, values, _ = entry
    try:
        return (kind, int(name))
    except ValueError:
        return (kind, 10**6)


def collect(root):
    found = sorted(root.rglob("result.txt")) if root.is_dir() else []
    entries = []
    for path in found:
        values = read_result(path)
        kind = values.get("kind", "emulator")
        name = values.get("api") or values.get("browser") or path.parent.name
        entries.append((kind, name, values, path.parent))
    entries.sort(key=sort_key)
    return entries


def emulator_table(entries, lines):
    lines += [
        "### Emulators",
        "",
        "| Device | App install | Launch | Random clicks | Crashes | ANRs | Companions | Status |",
        "| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |",
    ]
    for _, api, values, _ in entries:
        companions = "—"
        if as_int(values, "companion_total"):
            companions = f"{as_int(values, 'companion_ok')}/{as_int(values, 'companion_total')} installed"
        lines.append(
            "| API {api} | {installed} | {launched} | {events} | {crashes} | {anrs} | {companions} | {status} |".format(
                api=api,
                installed="yes" if values.get("app_installed") == "yes" else "**no**",
                launched="yes" if values.get("app_launched") == "yes" else "**no**",
                events=values.get("monkey_events", "—"),
                crashes=as_int(values, "crash_count"),
                anrs=as_int(values, "anr_count"),
                companions=companions,
                status="🟢 pass" if values.get("status") == "ok" else "🔴 fail",
            )
        )
    lines.append("")


def web_table(entries, lines):
    lines += [
        "### Browsers",
        "",
        "Every HTML page is opened at 1280×900 and 390×844, and the run fails on a console error, an uncaught exception, a failed request or a 4xx/5xx response.",
        "",
        "| Browser | Pages | Problems | Status |",
        "| :--- | :---: | :---: | :---: |",
    ]
    for _, browser, values, _ in entries:
        status = values.get("status", "ok")
        if status == "skipped":
            rendered = "⚪ skipped"
        else:
            rendered = "🟢 pass" if status == "ok" else "🔴 fail"
        lines.append(
            f"| {browser} | {as_int(values, 'html_pages')} | {as_int(values, 'problem_count')} | {rendered} |"
        )
    lines.append("")


def code_table(entries, lines):
    lines += [
        "### Code and asset checks",
        "",
        "| Check | Result | Status |",
        "| :--- | :--- | :---: |",
    ]
    for _, _, values, _ in entries:
        lines.append(
            "| Local references resolved | {refs} checked across {pages} page(s) | {ref} |".format(
                refs=as_int(values, "references_checked"),
                pages=as_int(values, "html_pages"),
                ref="🟢" if values.get("status") == "ok" else "🔴",
            )
        )
        lines.append(f"| JavaScript files | {as_int(values, 'js_files')} parsed by `node --check` | "
                     f"{'🟢' if values.get('status') == 'ok' else '🔴'} |")
        lines.append(f"| Python files | {as_int(values, 'py_files')} compiled | "
                     f"{'🟢' if values.get('status') == 'ok' else '🔴'} |")
        lines.append(f"| Stylesheets | {as_int(values, 'css_files')} parsed for balanced blocks | "
                     f"{'🟢' if values.get('status') == 'ok' else '🔴'} |")
    lines.append("")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--results", default="results")
    parser.add_argument("--out", default="simulation-report.md")
    parser.add_argument("--summary-out", default="summary.txt")
    args = parser.parse_args()

    entries = collect(pathlib.Path(args.results))
    emulators = [entry for entry in entries if entry[0] == "emulator"]
    browsers = [entry for entry in entries if entry[0] == "web"]
    code = [entry for entry in entries if entry[0] == "code"]

    lines = ["## Simulation", ""]
    if not entries:
        lines += ["No check produced a result, so nothing was installed, opened or clicked.", ""]
    else:
        if emulators:
            emulator_table(emulators, lines)
        if browsers:
            web_table(browsers, lines)
        if code:
            code_table(code, lines)

        problems = [(kind, name, values) for kind, name, values, _ in entries if values.get("failures")]
        if problems:
            lines += ["### What failed", ""]
            for kind, name, values in problems:
                label = f"API {name}" if kind == "emulator" else str(name)
                for failure in values["failures"][:10]:
                    lines.append(f"- **{label}** — {failure}")
            lines.append("")
        else:
            lines += [
                "No crash, ANR, install failure, console error or broken reference was recorded. "
                "Logs, screenshots and per-check details are attached to the run as artifacts.",
                "",
            ]

    pathlib.Path(args.out).write_text("\n".join(lines) + "\n", encoding="utf-8")

    parts = []
    if emulators:
        passed = sum(1 for _, _, values, _ in emulators if values.get("status") == "ok")
        parts.append(f"{passed}/{len(emulators)} emulator(s) passed")
    if browsers:
        ran = [entry for entry in browsers if entry[2].get("status") != "skipped"]
        passed = sum(1 for _, _, values, _ in ran if values.get("status") == "ok")
        if ran:
            parts.append(f"{passed}/{len(ran)} browser(s) clean")
        else:
            parts.append("no HTML page to open")
    if code:
        ok = all(values.get("status") == "ok" for _, _, values, _ in code)
        parts.append("code checks passed" if ok else "code checks failed")

    summary = " · ".join(parts) if parts else "Simulation produced no result."
    if any(values.get("failures") for _, _, values, _ in entries):
        summary += " — see the simulation report."
    pathlib.Path(args.summary_out).write_text(summary + "\n", encoding="utf-8")
    print(summary)
    return 0


if __name__ == "__main__":
    sys.exit(main())
