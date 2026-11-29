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
    # Model kadang mengulang satu jawaban untuk seluruh batch. Balasan pendek
    # ("Yes." / "Yeah.") boleh sama, jadi hanya kalimat >= 3 kata yang dihitung.
    # shortcut: perlu 3 kalimat berbeda, jadi batch hasil split berisi <= 2 cue selalu lolos.
    repeated: dict[str, set[str]] = {}
    for cue in sent:
        if len(strip_placeholders(cue.text).split()) >= 3:
            repeated.setdefault(strip_placeholders(answer[cue.id]).strip(), set()).add(cue.text)
    if any(len(sources) >= 3 for sources in repeated.values()):
        raise InvalidResponseError("terjemahan sama untuk kalimat yang berbeda")
    # Tanda tanya yang pindah menandakan teks bergeser ke cue tetangga.
    # shortcut: butuh 2 cue berbeda, jadi satu cue tidak pernah menggagalkan run;
    # pergeseran antar kalimat berita tidak terdeteksi.
    if sum(_is_question(cue.text) != _is_question(answer[cue.id]) for cue in sent) >= 2:
        raise InvalidResponseError("tanda tanya berpindah cue")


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


def _is_question(text: str) -> bool:
    return strip_placeholders(text).rstrip(" \n\"'”’)]♪").endswith("?")


def _blank_lines(text: str) -> int:
    return sum(not line.strip() for line in text.split("\n"))


def _controls(text: str) -> set[str]:
    return {char for char in text if char != "\n" and unicodedata.category(char) == "Cc"}


def validate_final(source: list[tuple[int, int]], output: list[tuple[int, int]]) -> None:
    if source != output:
        raise InvalidResponseError("jumlah, urutan, atau timing cue berubah")
