#!/usr/bin/env python3
"""Version ordering for the release workflows.

Names in this project are not strict SemVer: `1.2.0.PoC`, `1.3.0-alpha02` and
`1.3.0-rc1` all exist. Anything that starts with three numbers is ordered by
those numbers, and whatever follows is treated as a pre-release marker that
sorts before the plain release. A name with no numbers at all is not a version:
it is skipped when ranking, and rejected only when explicitly validated.
"""
import re
import sys

NUMBERED = re.compile(r"^([0-9]+)\.([0-9]+)\.([0-9]+)(.*)$")
PRERELEASE = re.compile(r"^[0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*$")


def parse(value):
    """Return a sortable key, or None when the value carries no version number."""
    text = (value or "").strip()
    if text[:1] in ("v", "V"):
        text = text[1:]
    # Longer than any Git tag name; also keeps int() below Python's digit limit.
    if len(text) > 255:
        return None
    match = NUMBERED.match(text)
    if match is None:
        return None
    major, minor, patch = (int(match.group(i)) for i in (1, 2, 3))
    rest = match.group(4)
    if "+" in rest:
        rest, metadata = rest.split("+", 1)
        if not PRERELEASE.match(metadata):
            return None
    if not rest:
        return (major, minor, patch, 1, ())
    if rest[0] not in ".-":
        return None
    suffix = rest[1:]
    if not PRERELEASE.match(suffix):
        return None
    identifiers = []
    for part in suffix.split("."):
        if not part:
            continue
        digits = re.match(r"^([A-Za-z]*)(\d+)$", part)
        if part.isdigit():
            identifiers.append((0, int(part)))
        elif digits:
            identifiers.append((1, digits.group(1).lower(), int(digits.group(2))))
        else:
            identifiers.append((1, part.lower(), 0))
    return (major, minor, patch, 0, tuple(identifiers))


def key(value):
    parsed = parse(value)
    if parsed is None:
        raise ValueError(f"not a version: {value}")
    return parsed


def validate(value):
    text = value or ""
    if text != text.strip():
        raise ValueError(f"versionName has surrounding whitespace: {value!r}")
    if not text.isascii():
        raise ValueError(f"versionName must be ASCII: {value}")
    if text[:1] in ("v", "V"):
        raise ValueError(f"versionName must not start with v: {value}")
    if parse(text) is None:
        raise ValueError(f"not a version: {value}")


def compare(left, right):
    a, b = parse(left), parse(right)
    if a is None or b is None:
        raise ValueError(f"not a version: {left if a is None else right}")
    if a[:4] != b[:4]:
        return (a[:4] > b[:4]) - (a[:4] < b[:4])
    for x, y in zip(a[4], b[4]):
        if x != y:
            return (x > y) - (x < y)
    return (len(a[4]) > len(b[4])) - (len(a[4]) < len(b[4]))


if __name__ == "__main__":
    if len(sys.argv) == 2 and sys.argv[1] == "max":
        versions = [line.strip() for line in sys.stdin if line.strip()]
        ranked = [v for v in versions if parse(v) is not None]
        for skipped in [v for v in versions if parse(v) is None]:
            print(f"skipping a name without a version number: {skipped}", file=sys.stderr)
        if ranked:
            print(max(ranked, key=parse))
    elif len(sys.argv) == 3 and sys.argv[1] == "validate":
        try:
            validate(sys.argv[2])
        except ValueError as error:
            print(error, file=sys.stderr)
            sys.exit(1)
    elif len(sys.argv) == 4 and sys.argv[1] == "compare":
        try:
            print(compare(sys.argv[2], sys.argv[3]))
        except ValueError as error:
            print(error, file=sys.stderr)
            sys.exit(1)
    else:
        raise SystemExit("usage: semver.py max | semver.py validate VERSION | semver.py compare LEFT RIGHT")
