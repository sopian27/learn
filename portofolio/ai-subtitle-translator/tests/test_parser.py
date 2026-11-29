from pathlib import Path

import pytest

from subtitle_translator.errors import InputError
from subtitle_translator.parser import MAX_BYTES, parse

OK = "1\n00:00:01,000 --> 00:00:02,000\n{text}\n"


def srt(tmp_path: Path, *blocks: str, name: str = "movie.srt", encoding: str = "utf-8") -> Path:
    path = tmp_path / name
    path.write_bytes("\n".join(blocks).encode(encoding))
    return path


@pytest.mark.parametrize("encoding", ["utf-8", "utf-8-sig"])
def test_utf8_and_bom(tmp_path: Path, encoding: str) -> None:
    document = parse(srt(tmp_path, OK.format(text="café"), encoding=encoding))
    assert document.texts == ["café"]
    assert document.timings == [(1000, 2000)]


@pytest.mark.parametrize("encoding", ["utf-16", "cp1252"])
def test_non_utf8_rejected(tmp_path: Path, encoding: str) -> None:
    with pytest.raises(InputError, match="UTF-8"):
        parse(srt(tmp_path, OK.format(text="café"), encoding=encoding))


def test_crlf_leaves_no_carriage_return(tmp_path: Path) -> None:
    path = tmp_path / "movie.srt"
    path.write_bytes(b"1\r\n00:00:01,000 --> 00:00:02,000\r\na\r\nb\r\n")
    assert parse(path).texts == ["a\nb"]


@pytest.mark.parametrize(
    "line",
    [
        "00:00:01,000 -> 00:00:02,000",
        "00:00:01,000 00:00:02,000",
        "00:01,000 --> 00:02,000",
        "00:00:01.000 --> 00:00:02.000",
    ],
)
def test_broken_timestamp_reports_line_number(tmp_path: Path, line: str) -> None:
    broken = f"2\n{line}\nhalo\n"
    with pytest.raises(InputError, match="baris 6"):
        parse(srt(tmp_path, OK.format(text="a"), broken))


@pytest.mark.parametrize("text", ["10:30 -> pulang", "-->", "1999", "Jam 10:30 --> pulang"])
def test_legit_dialog_accepted(tmp_path: Path, text: str) -> None:
    assert parse(srt(tmp_path, OK.format(text=text))).texts == [text]


@pytest.mark.parametrize("content", ["", "sampah\n"])
def test_no_cue_rejected(tmp_path: Path, content: str) -> None:
    with pytest.raises(InputError):
        parse(srt(tmp_path, content))


def test_cue_without_text_kept(tmp_path: Path) -> None:
    assert parse(srt(tmp_path, OK.format(text=""))).texts == [""]


@pytest.mark.parametrize("text", [r"C:\new", r"a\hb", "a ⟦0⟧", "⟧"])
def test_reserved_sequences_rejected(tmp_path: Path, text: str) -> None:
    with pytest.raises(InputError, match="baris 3"):
        parse(srt(tmp_path, OK.format(text=text)))


def test_ass_override_tag_accepted(tmp_path: Path) -> None:
    assert parse(srt(tmp_path, OK.format(text=r"{\an8}Top"))).texts == [r"{\an8}Top"]


def test_size_limit(tmp_path: Path) -> None:
    head = OK.format(text="a").encode()
    path = tmp_path / "movie.srt"
    path.write_bytes(head + b"\n" * (MAX_BYTES - len(head)))
    assert parse(path).texts == ["a"]
    path.write_bytes(head + b"\n" * (MAX_BYTES - len(head) + 1))
    with pytest.raises(InputError, match="5 MB"):
        parse(path)


@pytest.mark.parametrize("name", ["missing.srt", "dir.srt", "movie.txt"])
def test_bad_path(tmp_path: Path, name: str) -> None:
    (tmp_path / "dir.srt").mkdir()
    (tmp_path / "movie.txt").write_text(OK.format(text="a"), encoding="utf-8")
    with pytest.raises(InputError):
        parse(tmp_path / name)


def test_extension_case_insensitive(tmp_path: Path) -> None:
    assert parse(srt(tmp_path, OK.format(text="a"), name="FILM.SRT")).texts == ["a"]
