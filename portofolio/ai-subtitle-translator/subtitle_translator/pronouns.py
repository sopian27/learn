"""Ubah kata ganti formal jadi santai: saya -> aku, Anda -> kamu.

Dikerjakan di kode karena model kecil tidak konsisten mematuhi instruksi gaya.
"""

import re

from subtitle_translator.tags import PLACEHOLDER, TAG

PRONOUN = re.compile(r"\b(saya|anda)\b", re.IGNORECASE)


def informal(text: str) -> str:
    return PRONOUN.sub(_replace, text)


def _replace(match: re.Match[str]) -> str:
    word = match.group()
    new = "aku" if word.lower() == "saya" else "kamu"
    if word.isupper():
        return new.upper()
    # "Anda" selalu berhuruf besar, jadi kapitalnya ditentukan dari posisi di kalimat.
    if word.lower() == "anda":
        capital = _starts_sentence(match.string[: match.start()])
    else:
        capital = word[0].isupper()
    return new.capitalize() if capital else new


def _starts_sentence(before: str) -> bool:
    head = TAG.sub("", PLACEHOLDER.sub("", before)).rstrip(" \n\"'“”‘’([-")
    return not head or head.endswith((".", "?", "!", "…"))
