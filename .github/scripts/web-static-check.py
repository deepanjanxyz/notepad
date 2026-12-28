#!/usr/bin/env python3
"""Static checks for the web assets: every local reference resolves, every CSS
block is balanced, and every Python file compiles.

Nothing here needs a browser, so it runs before the browser matrix and gives a
precise reason when a page would break.
"""
import argparse
import pathlib
import re
import subprocess
import sys
import tempfile
from html.parser import HTMLParser

CSS_TOKEN = re.compile(
    r"""/\*.*?\*/|url\(\s*(?:"([^"]*)"|'([^']*)'|([^\s"')]+))\s*\)"""
    r"""|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|([{}])""",
    re.IGNORECASE | re.DOTALL,
)
SKIP_PREFIX = ("http://", "https://", "//", "data:", "mailto:", "tel:", "javascript:", "#")
ROUTE = "__route__"


class HTMLReferences(HTMLParser):
    def __init__(self, text):
        super().__init__()
        self.references = []
        self.feed(text)
        self.close()

    def handle_starttag(self, tag, attrs):
        self.references.extend(value for name, value in attrs if name in {"src", "href"} and value)


def html_pages(root):
    # `.htm` counts too: the browser job discovers both, and a page it opens is a
    # page whose references have to resolve.
    return sorted(
        p for p in root.rglob("*")
        if p.is_file() and p.suffix.lower() in {".html", ".htm"} and ".git" not in p.parts
    )


def web_assets(root):
    suffixes = {".html", ".htm", ".css", ".js", ".mjs"}
    return sorted(p for p in root.rglob("*") if p.is_file() and p.suffix.lower() in suffixes and ".git" not in p.parts)


def resolve(root, source, reference):
    """Returns None when the reference resolves, ROUTE when it is a runtime
    endpoint, and a message when a file the page needs is missing."""
    if reference.startswith(SKIP_PREFIX):
        return None
    # A query or fragment is not part of the filename: url(icon.svg?v=1) points at
    # icon.svg, and a cache-busting suffix must not read as a missing asset.
    reference = reference.split("#", 1)[0].split("?", 1)[0]
    if not reference:
        return None
    # A reference starting with "/" is served from the document root, not from the
    # filesystem root, so it is resolved against the repository instead.
    relative = reference.lstrip("/")
    target = (root / relative if reference.startswith("/") else source.parent / relative).resolve()
    candidates = [target]
    if target.suffix == "":
        candidates += [target.with_suffix(".html"), target / "index.html"]
    for candidate in candidates:
        if candidate.is_file():
            return None
    if target.suffix == "" or reference == "/cert.pem":
        # Something like href="api/certificate" is an endpoint the companion app
        # serves at runtime, not a file that has to exist in the tree.
        return ROUTE
    try:
        shown = target.relative_to(root.resolve())
    except ValueError:
        shown = target
    return f"{source.relative_to(root)} -> {reference} (missing: {shown})"


def scan_css(path):
    text = path.read_text(encoding="utf-8", errors="replace")
    references = []
    opens = closes = 0
    # Consume comments and strings as whole tokens so their contents are ignored.
    for double_quoted, single_quoted, unquoted, brace in CSS_TOKEN.findall(text):
        reference = double_quoted or single_quoted or unquoted
        if reference:
            references.append(reference)
        opens += brace == "{"
        closes += brace == "}"
    problems = []
    if opens != closes:
        problems.append(f"{path.name}: {opens} '{{' against {closes} '}}' — a rule block is unbalanced")
    return references, problems


def check_python(root):
    problems = []
    files = sorted(p for p in root.rglob("*.py") if ".git" not in p.parts)
    for path in files:
        result = subprocess.run(
            [sys.executable, "-m", "py_compile", str(path)],
            capture_output=True,
            text=True,
        )
        if result.returncode != 0:
            problems.append(f"{path.relative_to(root)} does not compile: {result.stderr.strip().splitlines()[-1]}")
    return files, problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", default=".")
    parser.add_argument("--out-dir", default="simulation-out/code")
    args = parser.parse_args()

    root = pathlib.Path(args.root).resolve()
    out_dir = pathlib.Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)

    pages = html_pages(root)
    assets = web_assets(root)
    css_files = [p for p in assets if p.suffix.lower() == ".css"]
    js_files = [p for p in assets if p.suffix.lower() in {".js", ".mjs"}]

    problems = []
    checked_refs = 0
    routes = 0
    for page in pages:
        text = page.read_text(encoding="utf-8", errors="replace")
        for reference in HTMLReferences(text).references:
            checked_refs += 1
            problem = resolve(root, page, reference)
            if problem == ROUTE:
                routes += 1
            elif problem:
                problems.append(problem)
    for stylesheet in css_files:
        references, css_problems = scan_css(stylesheet)
        for reference in references:
            checked_refs += 1
            problem = resolve(root, stylesheet, reference)
            if problem == ROUTE:
                routes += 1
            elif problem:
                problems.append(problem)
        problems.extend(css_problems)

    python_files, python_problems = check_python(root)
    problems.extend(python_problems)

    # JavaScript syntax: node --check parses a script; a file with import/export
    # is a module, so it is checked through a .mjs copy. The copy goes to a scratch
    # directory with a unique name: two modules called the same in different
    # folders must not share a file, and no copy belongs in the artifacts.
    js_problems = []
    with tempfile.TemporaryDirectory() as scratch:
        for index, script in enumerate(js_files):
            text = script.read_text(encoding="utf-8", errors="replace")
            is_module = re.search(r"^\s*(?:import|export)\s", text, re.MULTILINE) is not None
            target = script
            if is_module and script.suffix.lower() == ".js":
                target = pathlib.Path(scratch) / f"module-{index}.mjs"
                target.write_text(text, encoding="utf-8")
            result = subprocess.run(["node", "--check", str(target)], capture_output=True, text=True)
            if result.returncode != 0:
                first = (result.stderr.strip().splitlines() or ["unknown error"])[0]
                js_problems.append(f"{script.relative_to(root)} does not parse: {first}")
    problems.extend(js_problems)

    status = "ok" if not problems else "fail"
    values = {
        "kind": "code",
        "status": status,
        "html_pages": len(pages),
        "css_files": len(css_files),
        "js_files": len(js_files),
        "py_files": len(python_files),
        "references_checked": checked_refs,
        "runtime_routes": routes,
        "problem_count": len(problems),
    }
    lines = [f"{key}={value}" for key, value in values.items()]
    lines += [f"failure={problem}" for problem in problems]
    (out_dir / "result.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")

    print(f"{len(pages)} HTML page(s), {len(css_files)} CSS, {len(js_files)} JS, {len(python_files)} Python, "
          f"{checked_refs} reference(s) checked ({routes} runtime route(s)), {len(problems)} problem(s)")
    for problem in problems:
        print(f"  - {problem}")
    return 0 if status == "ok" else 1


if __name__ == "__main__":
    sys.exit(main())
