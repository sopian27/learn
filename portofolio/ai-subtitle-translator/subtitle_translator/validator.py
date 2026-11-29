"""Aturan atas jawaban model. Jawaban model diperlakukan sebagai input tak tepercaya."""

import unicodedata

from subtitle_translator.errors import InvalidResponseError
from subtitle_translator.models import Cue
from subtitle_translator.tags import PLACEHOLDER, TAG, strip_placeholders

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
    if not strip_placeholders(text).strip():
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
    # Baris kosong dan control character yang sudah ada di sumber bukan salah model.
    if _blank_lines(text) > _blank_lines(source):
        return "baris kosong"
    if any(escape in text for escape in ASS_ESCAPES):
        return "memuat \\N, \\n, atau \\h"
    if _controls(text) - _controls(source):
        return "control character"
    return None


def _blank_lines(text: str) -> int:
    return sum(not line.strip() for line in text.split("\n"))


def _controls(text: str) -> set[str]:
    return {char for char in text if char != "\n" and unicodedata.category(char) == "Cc"}


def validate_final(source: list[tuple[int, int]], output: list[tuple[int, int]]) -> None:
    if source != output:
        raise InvalidResponseError("jumlah, urutan, atau timing cue berubah")
