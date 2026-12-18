#!/usr/bin/env python3
"""Assembles the simulation report from the per-device result.txt files.

Every device writes plain key=value lines, so this script never parses logs: it
only summarises what the run already decided. A missing device result is reported
as such instead of being dropped.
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


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--results", default="results")
    parser.add_argument("--out", default="simulation-report.md")
    parser.add_argument("--summary-out", default="summary.txt")
    args = parser.parse_args()

    root = pathlib.Path(args.results)
    found = sorted(root.rglob("result.txt")) if root.is_dir() else []

    rows = []
    for path in found:
        values = read_result(path)
        api = values.get("api") or path.parent.name.replace("api-", "")
        try:
            api_sort = int(api)
        except ValueError:
            api_sort = 10**6
        rows.append((api_sort, api, values, path.parent))
    rows.sort(key=lambda row: row[0])

    lines = ["## Simulation (emulator stress run)", ""]
    if not rows:
        lines += [
            "No device result was produced, so nothing was installed or clicked.",
            "",
        ]
    else:
        lines += [
            "| Device | App install | Launch | Random clicks | Crashes | ANRs | Companions | Status |",
            "| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |",
        ]
        for _, api, values, _ in rows:
            ok = values.get("status") == "ok"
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
                    status="🟢 pass" if ok else "🔴 fail",
                )
            )
        lines.append("")

        problems = [(api, values) for _, api, values, _ in rows if values.get("failures")]
        if problems:
            lines += ["### What failed", ""]
            for api, values in problems:
                for failure in values["failures"]:
                    lines.append(f"- **API {api}** — {failure}")
            lines.append("")
        else:
            lines += [
                "No crash, ANR or install failure was recorded on any device. "
                "Logs, screenshots and exit info are attached to the run as artifacts.",
                "",
            ]

    pathlib.Path(args.out).write_text("\n".join(lines) + "\n", encoding="utf-8")

    passed = sum(1 for _, _, values, _ in rows if values.get("status") == "ok")
    total = len(rows)
    if total == 0:
        summary = "Simulation produced no device result."
    else:
        apis = ", ".join(f"API {api}" for _, api, _, _ in rows)
        events = rows[0][2].get("monkey_events", "?")
        summary = f"{passed}/{total} device(s) passed ({apis}); {events} random clicks each."
        if passed != total:
            summary += " Crashes or ANRs were recorded — see the simulation report."
    pathlib.Path(args.summary_out).write_text(summary + "\n", encoding="utf-8")
    print(summary)
    return 0


if __name__ == "__main__":
    sys.exit(main())
