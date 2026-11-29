"""Render dan tulis output. File lama tidak pernah tertinggal setengah tertimpa."""

import copy
import os
import tempfile
from pathlib import Path

from subtitle_translator.errors import OutputError
from subtitle_translator.parser import Document


def output_path(source: Path) -> Path:
    return source.with_suffix(".id.srt")


def check_target(target: Path, force: bool) -> None:
    if target.exists() and not force:
        raise OutputError(f"File output sudah ada: {target}. Pakai --force untuk menimpa.")


def render(document: Document, texts: list[str]) -> str:
    subs = copy.deepcopy(document.subs)
    for event, text in zip(subs, texts, strict=True):
        event.text = text.replace("\n", r"\N")
    return subs.to_string("srt", keep_ssa_tags=True)


def write(target: Path, content: str, force: bool) -> None:
    temp: Path | None = None
    try:
        # Folder yang sama dengan target supaya os.replace atomik.
        with tempfile.NamedTemporaryFile(
            "w", encoding="utf-8", dir=target.parent, suffix=".tmp", delete=False
        ) as file:
            temp = Path(file.name)
            file.write(content)
        check_target(target, force)
        os.replace(temp, target)
    except OSError as error:
        raise OutputError(f"Gagal menulis {target}: {error.strerror or error}") from error
    finally:
        if temp is not None:
            temp.unlink(missing_ok=True)
