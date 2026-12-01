"""Append an English translation to a pull request written in another language.

The original text is never modified: the translation is added below it inside
a collapsed block, marked so the next run can find and update it instead of
stacking a second copy.
"""

from __future__ import annotations

import os
import re
import sys

from . import common as c
from . import engines

MARKER = "<!-- i18n:pr-body-en -->"
MIN_CHARS = 60
MIN_CONFIDENCE = 0.75

FENCE_RE = re.compile(r"```.*?```", re.S)
INLINE_CODE_RE = re.compile(r"`[^`\n]*`")
IMAGE_RE = re.compile(r"!\[[^\]]*\]\([^)]*\)")
LINK_RE = re.compile(r"\[([^\]]*)\]\([^)]*\)")
URL_RE = re.compile(r"https?://\S+")
HTML_RE = re.compile(r"<[^>]+>")


def strip_markup(text: str) -> str:
    """What is left after removing everything that is not prose."""
    text = FENCE_RE.sub(" ", text)
    text = INLINE_CODE_RE.sub(" ", text)
    text = IMAGE_RE.sub(" ", text)
    text = LINK_RE.sub(r"\1", text)
    text = URL_RE.sub(" ", text)
    text = HTML_RE.sub(" ", text)
    return re.sub(r"\s+", " ", text).strip()


def detect(text: str) -> tuple[str, float]:
    from lingua import Language, LanguageDetectorBuilder

    languages = [
        Language.ENGLISH, Language.BENGALI, Language.HINDI, Language.TAMIL,
        Language.TELUGU, Language.MARATHI, Language.GUJARATI, Language.KANNADA,
        Language.MALAYALAM, Language.PUNJABI, Language.URDU, Language.ODIA,
        Language.ASSAMESE, Language.SPANISH, Language.FRENCH, Language.GERMAN,
        Language.PORTUGUESE, Language.RUSSIAN, Language.ARABIC, Language.JAPANESE,
        Language.KOREAN, Language.CHINESE, Language.ITALIAN, Language.DUTCH,
        Language.TURKISH, Language.VIETNAMESE, Language.INDONESIAN, Language.POLISH,
    ]
    detector = LanguageDetectorBuilder.from_languages(*languages).build()
    result = detector.compute_language_confidence_values(text)[0]
    return result.language.iso_code_639_1.name.lower(), float(result.value)


def split_blocks(text: str) -> list[str]:
    """Keep code fences intact; everything else can be translated."""
    parts = re.split(r"(```.*?```)", text, flags=re.S)
    return parts


def translate_body(config: dict, body: str, locale: str) -> str:
    parts = split_blocks(body)
    prose = [p for p in parts if not p.lstrip().startswith("```")]
    lines: list[str] = []
    for part in prose:
        for line in part.split("\n"):
            stripped = line.strip()
            if stripped and not stripped.startswith(("#", "-", "*", ">", "|", "!")):
                lines.append(stripped)

    unique = list(dict.fromkeys(lines))
    if not unique:
        return ""
    mapping = engines.translate_all(config, [(locale, text) for text in unique]).get(locale, {})

    out = []
    for part in parts:
        if part.lstrip().startswith("```"):
            out.append(part)
            continue
        rebuilt = []
        for line in part.split("\n"):
            stripped = line.strip()
            if stripped in mapping:
                indent = line[: len(line) - len(line.lstrip())]
                rebuilt.append(indent + mapping[stripped])
            else:
                rebuilt.append(line)
        out.append("\n".join(rebuilt))
    return "".join(out).strip()


def english_block(translation: str) -> str:
    return (
        f"{MARKER}\n"
        f"<details>\n"
        f"<summary>English translation (automatic)</summary>\n\n"
        f"{translation}\n\n"
        f"</details>\n"
    )


def read_body() -> str:
    """Prefer the event payload: it survives quotes, newlines and emoji."""
    path = os.environ.get("EVENT_PATH")
    if path and os.path.exists(path):
        import json

        with open(path, encoding="utf-8") as fh:
            event = json.load(fh)
        return (event.get("pull_request") or {}).get("body") or ""
    return os.environ.get("PR_BODY", "") or ""


def write_output(**values: str) -> None:
    path = os.environ.get("GITHUB_OUTPUT")
    if not path:
        for key, value in values.items():
            print(f"{key}={value}")
        return
    with open(path, "a", encoding="utf-8") as fh:
        for key, value in values.items():
            fh.write(f"{key}={value}\n")


def main(argv: list[str] | None = None) -> int:
    import argparse

    parser = argparse.ArgumentParser(prog="prtext")
    parser.add_argument("--detect-only", action="store_true")
    args = parser.parse_args(argv)

    root = c.repo_root()
    config = c.load_config(root)

    body = read_body()
    if MARKER in body:
        print("already translated; nothing to do")
        write_output(needs="false", locale="")
        return 0

    prose = strip_markup(body)
    if len(prose) < MIN_CHARS:
        print(f"body too short to detect reliably ({len(prose)} chars)")
        write_output(needs="false", locale="")
        return 0

    locale, confidence = detect(prose)
    print(f"detected {locale} at {confidence:.2f} confidence")
    if locale == "en" or confidence < MIN_CONFIDENCE:
        print("English or too uncertain; nothing to do")
        write_output(needs="false", locale=locale)
        return 0

    write_output(needs="true", locale=locale)
    if args.detect_only:
        return 0

    translated = translate_body(config, body, locale)
    if not translated:
        print("no translatable prose found")
        return 0

    out = os.environ.get("PR_BODY_OUT", "pr-body-out.md")
    os.makedirs(os.path.dirname(out) or ".", exist_ok=True)
    with open(out, "w", encoding="utf-8") as fh:
        fh.write(body.rstrip() + "\n\n" + english_block(translated))
    print(f"wrote {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
