"""Aturan atas jawaban model. Jawaban model diperlakukan sebagai input tak tepercaya."""

import unicodedata

from subtitle_translator.errors import InvalidResponseError
from subtitle_translator.models import Cue
from subtitle_translator.tags import PLACEHOLDER, TAG

ASS_ESCAPES = (r"\N", r"\n", r"\h")


def validate_batch(sent: list[Cue], answer: dict[int, str]) -> None:
    if set(answer) != {cue.id for cue in sent}:
        raise InvalidResponseError("id jawaban tidak sama dengan id yang dikirim")
    for cue in sent:
        rule = _broken_rule(cue.text, answer[cue.id])
        if rule:
            # Tanpa teks dialog: pesan ini masuk log.
            raise InvalidResponseError(f"cue {cue.id}: {rule}")


def _broken_rule(source: str, text: str) -> str | None:
    if not text.strip():
        return "teks kosong"
    if PLACEHOLDER.findall(text) != PLACEHOLDER.findall(source):
        return "placeholder berubah"
    rest = PLACEHOLDER.sub("", text)
    if "⟦" in rest or "⟧" in rest:
        return "placeholder rusak"
    if TAG.search(text):
        return "tag baru"
    if text.count("-->") > source.count("-->"):
        return "memuat -->"
    if any(not line.strip() for line in text.split("\n")):
        return "baris kosong"
    if any(escape in text for escape in ASS_ESCAPES):
        return "memuat \\N, \\n, atau \\h"
    if any(char != "\n" and unicodedata.category(char) == "Cc" for char in text):
        return "control character"
    return None


def validate_final(source: list[tuple[int, int]], output: list[tuple[int, int]]) -> None:
    if source != output:
        raise InvalidResponseError("jumlah, urutan, atau timing cue berubah")
