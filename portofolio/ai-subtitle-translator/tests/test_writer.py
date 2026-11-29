import os
import re
from pathlib import Path

import pytest

from subtitle_translator.errors import OutputError
from subtitle_translator.parser import parse, parse_text
from subtitle_translator.writer import check_target, output_path, render, write

SOURCE = (
    "7\n01:00:05,000 --> 01:00:06,000\nsatu\n\n"
    "3\n00:00:01,000 --> 00:00:02,000\n{\\an8}dua\n\n"
    "4\n00:00:09,000 --> 00:00:08,000\n\n\n"
    "5\n00:00:10,000 --> 00:00:11,000\n<i>a\nb</i>\n"
)


def source_file(tmp_path: Path) -> Path:
    path = tmp_path / "movie.srt"
    path.write_text(SOURCE, encoding="utf-8")
    return path


def test_round_trip_keeps_order_and_timing(tmp_path: Path) -> None:
    document = parse(source_file(tmp_path))
    content = render(document, document.texts)
    output = parse_text(content)
    assert output.timings == document.timings
    assert output.texts == document.texts
    assert re.findall(r"^(\d+)\n\d\d:", content, re.MULTILINE) == ["1", "2", "3", "4"]


def test_render_does_not_change_document(tmp_path: Path) -> None:
    document = parse(source_file(tmp_path))
    before = document.texts
    output = parse_text(render(document, ["x\ny", "b", "c", "d"]))
    assert output.texts == ["x\ny", "b", "c", "d"]
    assert document.texts == before


@pytest.mark.parametrize(
    "name,expected",
    [
        ("movie.srt", "movie.id.srt"),
        ("FILM.SRT", "FILM.id.srt"),
        ("movie.en.srt", "movie.en.id.srt"),
        ("film 日本 v2.srt", "film 日本 v2.id.srt"),
    ],
)
def test_output_name(name: str, expected: str) -> None:
    assert output_path(Path("dir") / name) == Path("dir") / expected


def test_existing_target(tmp_path: Path) -> None:
    target = tmp_path / "movie.id.srt"
    target.write_text("lama", encoding="utf-8")
    with pytest.raises(OutputError, match="--force"):
        check_target(target, force=False)
    with pytest.raises(OutputError):
        write(target, "baru", force=False)
    assert target.read_text(encoding="utf-8") == "lama"
    write(target, "baru", force=True)
    assert target.read_text(encoding="utf-8") == "baru"


def test_source_unchanged(tmp_path: Path) -> None:
    source = source_file(tmp_path)
    before = source.read_bytes()
    document = parse(source)
    write(output_path(source), render(document, document.texts), force=False)
    assert source.read_bytes() == before


@pytest.mark.parametrize(
    "error,raised", [(OSError, OutputError), (KeyboardInterrupt, KeyboardInterrupt)]
)
def test_failure_leaves_nothing(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
    error: type[BaseException],
    raised: type[BaseException],
) -> None:
    target = tmp_path / "movie.id.srt"

    def fail(*args: object) -> None:
        raise error()

    with monkeypatch.context() as patch:
        patch.setattr(os, "replace", fail)
        with pytest.raises(raised):
            write(target, "isi", force=False)
    assert list(tmp_path.iterdir()) == []
    write(target, "isi", force=False)
    assert target.read_text(encoding="utf-8") == "isi"
