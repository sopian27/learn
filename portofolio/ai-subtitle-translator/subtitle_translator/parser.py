"""Baca dan periksa file .srt.

pysubs2 membuang blok rusak tanpa peringatan, jadi teks mentah diperiksa lebih dulu.
"""

import re
from dataclasses import dataclass
from pathlib import Path

import pysubs2

from subtitle_translator.errors import InputError

MAX_BYTES = 5 * 1024 * 1024

FULL = re.compile(r"^\s*\d{1,2}:\d{2}:\d{2},\d{3}\s*-->\s*\d{1,2}:\d{2}:\d{2},\d{3}(\s.*)?$")
SUSPECT = re.compile(r"^\s*(\d+:\d\d.*-->|\d+:\d\d:\d\d.*(>|\d+:\d\d))")
BRACES = re.compile(r"\{[^{}]*\}")
ASS_ESCAPES = (r"\N", r"\n", r"\h")  # pysubs2 mengartikannya sebagai baris baru atau spasi
PLACEHOLDER_CHARS = ("⟦", "⟧")


@dataclass(frozen=True)
class Document:
    subs: pysubs2.SSAFile

    @property
    def texts(self) -> list[str]:
        return [event.text.replace(r"\N", "\n") for event in self.subs]

    @property
    def timings(self) -> list[tuple[int, int]]:
        return [(event.start, event.end) for event in self.subs]


def parse(path: Path) -> Document:
    if path.suffix.lower() != ".srt":
        raise InputError(f"Bukan file .srt: {path}")
    if not path.is_file():
        raise InputError(f"File tidak ditemukan: {path}")
    try:
        with path.open("rb") as file:
            data = file.read(MAX_BYTES + 1)
    except OSError as error:
        raise InputError(f"File tidak bisa dibaca: {path} ({error.strerror})") from error
    if len(data) > MAX_BYTES:
        raise InputError(f"File lebih dari 5 MB: {path}")
    try:
        content = data.decode("utf-8-sig")
    except UnicodeDecodeError as error:
        raise InputError(f"File bukan UTF-8: {path}. Simpan ulang sebagai UTF-8.") from error
    return parse_text(content)


def parse_text(content: str) -> Document:
    content = content.replace("\r\n", "\n").replace("\r", "\n")
    timestamps = 0
    # Pesan error hanya memuat nomor baris, tidak pernah isi dialog.
    for number, line in enumerate(content.split("\n"), start=1):
        if FULL.match(line):
            timestamps += 1
        elif SUSPECT.match(line):
            raise InputError(f"Baris timestamp rusak di baris {number}")
        elif any(char in line for char in PLACEHOLDER_CHARS):
            raise InputError(f"Karakter ⟦ atau ⟧ tidak didukung, baris {number}")
        elif any(escape in BRACES.sub("", line) for escape in ASS_ESCAPES):
            raise InputError(f"Teks \\N, \\n, atau \\h tidak didukung, baris {number}")

    subs = pysubs2.SSAFile.from_string(content, format_="srt", keep_html_tags=True)
    if timestamps == 0 or timestamps != len(subs):
        raise InputError(f"Struktur SRT tidak valid: {timestamps} timestamp, {len(subs)} cue")
    return Document(subs)
