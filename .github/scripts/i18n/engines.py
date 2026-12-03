"""Translation engines.

Two local models, both free and permissively licensed, both CPU-only:

* indic    - IndicTrans2 (MIT, ~1 GB) for the 11+ Indian languages, where its
             quality is clearly better than a general model.
* general  - MADLAD-400-3B-MT int8 (Apache-2.0, ~4.7 GB) for everything else,
             419 languages.

`stub` exists so the pipeline can be exercised end to end without downloading
a model. It never runs in CI.
"""

from __future__ import annotations

import os
from typing import Iterable

from . import common as c


class Engine:
    name = "base"

    def translate(self, texts: list[str], locale: str) -> list[str]:
        raise NotImplementedError


def _reject_capped_outputs(generated, decoded, max_new_tokens, eos_token_id) -> list[str]:
    """Treat rows that reach the generation limit without EOS as missing translations."""
    # These encoder-decoder models return a decoder start token before the output.
    if generated.shape[-1] <= max_new_tokens:
        return decoded
    eos_ids = {eos_token_id} if isinstance(eos_token_id, int) else set(eos_token_id or [])
    return [
        text if eos_ids.intersection(tokens[1 : max_new_tokens + 1]) else ""
        for tokens, text in zip(generated.tolist(), decoded)
    ]


class StubEngine(Engine):
    """Marks every string so the plumbing can be tested offline."""

    name = "stub"

    def translate(self, texts: list[str], locale: str) -> list[str]:
        return [f"[{locale}] {text}" for text in texts]


class IndicTrans2Engine(Engine):
    name = "indictrans2"

    def __init__(self, model_id: str, num_beams: int = 4, max_new_tokens: int = 256):
        import torch
        from transformers import AutoModelForSeq2SeqLM, AutoTokenizer

        self._torch = torch
        self.num_beams = num_beams
        self.max_new_tokens = max_new_tokens
        self.tokenizer = AutoTokenizer.from_pretrained(model_id, trust_remote_code=True)
        self.model = AutoModelForSeq2SeqLM.from_pretrained(model_id, trust_remote_code=True)
        self.model.eval()
        torch.set_num_threads(max(1, (os.cpu_count() or 2)))

    def translate(self, texts: list[str], locale: str) -> list[str]:
        from IndicTransToolkit.processor import IndicProcessor

        ip = IndicProcessor(inference=True)
        batch = ip.preprocess_batch(list(texts), src_lang="eng_Latn", tgt_lang=locale)
        inputs = self.tokenizer(
            batch, truncation=True, padding="longest", return_tensors="pt", return_attention_mask=True
        )
        with self._torch.no_grad():
            generated = self.model.generate(
                **inputs,
                # The bundled modeling file predates the Cache objects in newer
                # transformers and breaks on them; no cache keeps it on the
                # tuple/None path it was written for.
                use_cache=False,
                min_length=0,
                max_new_tokens=self.max_new_tokens,
                num_beams=self.num_beams,
                num_return_sequences=1,
            )
        decoded = self.tokenizer.batch_decode(
            generated, skip_special_tokens=True, clean_up_tokenization_spaces=True
        )
        translated = ip.postprocess_batch(decoded, lang=locale)
        return _reject_capped_outputs(
            generated, translated, self.max_new_tokens, self.model.generation_config.eos_token_id
        )


class MadladEngine(Engine):
    """MADLAD-400 needs a <2xx> target prefix and has no forced BOS token.

    Omitting the prefix makes it translate into the wrong language silently,
    so the prefix is applied here and never by callers.
    """

    name = "madlad"

    def __init__(
        self,
        model_id: str,
        subfolder: str | None = None,
        tokenizer_id: str = "google/madlad400-3b-mt",
        num_beams: int = 4,
        max_new_tokens: int = 256,
    ):
        from optimum.onnxruntime import ORTModelForSeq2SeqLM
        from transformers import AutoTokenizer

        self.num_beams = num_beams
        self.max_new_tokens = max_new_tokens
        self.tokenizer = AutoTokenizer.from_pretrained(tokenizer_id)
        kwargs = {"subfolder": subfolder} if subfolder else {}
        self.model = ORTModelForSeq2SeqLM.from_pretrained(model_id, **kwargs)

    def translate(self, texts: list[str], locale: str) -> list[str]:
        prefix = f"<2{locale}> "
        inputs = self.tokenizer(
            [prefix + text for text in texts],
            return_tensors="pt",
            padding=True,
            truncation=True,
            max_length=512,
        )
        generated = self.model.generate(
            **inputs, num_beams=self.num_beams, max_new_tokens=self.max_new_tokens
        )
        decoded = self.tokenizer.batch_decode(generated, skip_special_tokens=True)
        return _reject_capped_outputs(
            generated, decoded, self.max_new_tokens, self.model.generation_config.eos_token_id
        )


def language_tags(config: dict, locale: str) -> dict:
    known = (config.get("languages") or {}).get(locale) or {}
    return {
        "indic": known.get("indic"),
        "madlad": known.get("madlad") or locale,
    }


def build(config: dict, force: str | None = None) -> Engine:
    """Pick an engine once; the caller decides which locale goes where."""
    choice = force or os.environ.get("I18N_ENGINE") or ""
    if choice == "stub":
        return StubEngine()
    engines = config.get("engines") or {}
    general = engines.get("general") or {}
    if choice == "madlad" or not (engines.get("indic") or {}).get("model"):
        return MadladEngine(
            general.get("model"),
            general.get("subfolder"),
            num_beams=config.get("num_beams", 4),
            max_new_tokens=config.get("max_new_tokens", 256),
        )
    indic = engines.get("indic") or {}
    return IndicTrans2Engine(
        indic.get("model"),
        num_beams=config.get("num_beams", 4),
        max_new_tokens=config.get("max_new_tokens", 256),
    )


def translate_all(
    config: dict, items: Iterable[tuple[str, str]], force: str | None = None
) -> dict[str, dict[str, str]]:
    """Translate (locale, text) pairs, routing each locale to the right model.

    Returns locale -> {source text: translation}. Keyed by locale because the
    same English string is translated once per language, and a flat map would
    let one language overwrite another's result.
    """
    override = force or os.environ.get("I18N_ENGINE") or ""
    by_locale: dict[str, list[str]] = {}
    for locale, text in items:
        by_locale.setdefault(locale, [])
        if text not in by_locale[locale]:
            by_locale[locale].append(text)

    if not by_locale:
        return {}

    batch_size = int(config.get("batch_size", 16))
    results: dict[str, dict[str, str]] = {}
    general = None
    indic = None

    for locale, texts in by_locale.items():
        tags = language_tags(config, locale)
        if override or tags["indic"]:
            indic = indic or build(config, force=override or "indictrans2")
            engine = indic
            tag = tags["madlad"] if engine.name == "madlad" else tags["indic"] or tags["madlad"]
        else:
            general = general or build(config, force="madlad")
            engine, tag = general, tags["madlad"]

        for start in range(0, len(texts), batch_size):
            chunk = texts[start : start + batch_size]
            out = engine.translate(chunk, tag)
            if len(out) != len(chunk):
                raise RuntimeError(
                    f"{engine.name} returned {len(out)} results for {len(chunk)} inputs"
                )
            bucket = results.setdefault(locale, {})
            for source, translated in zip(chunk, out):
                bucket[source] = translated.strip()
    return results
