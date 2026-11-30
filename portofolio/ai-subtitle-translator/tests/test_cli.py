from pathlib import Path

import pytest
from typer.testing import CliRunner, Result

from subtitle_translator import cli
from subtitle_translator.config import Settings
from subtitle_translator.errors import FatalError, UnavailableError
from subtitle_translator.models import Cue
from subtitle_translator.parser import parse

runner = CliRunner()


class FakeProvider:
    def __init__(self) -> None:
        self.calls: list[list[Cue]] = []
        self.settings: Settings | None = None
        self.error: BaseException | None = None
        self.closed = False

    def translate(self, cues: list[Cue], context: list[str]) -> dict[int, str]:
        self.calls.append(cues)
        if self.error is not None:
            raise self.error
        return {cue.id: f"ID {cue.text}" for cue in cues}

    def close(self) -> None:
        self.closed = True


@pytest.fixture
def provider(monkeypatch: pytest.MonkeyPatch) -> FakeProvider:
    fake = FakeProvider()

    def make(settings: Settings) -> FakeProvider:
        fake.settings = settings
        return fake

    monkeypatch.setattr(cli, "make_provider", make)
    monkeypatch.setattr("time.sleep", lambda seconds: None)
    for name in ("ENDPOINT", "MODEL", "TEMPERATURE", "BATCH_SIZE", "CONTEXT_SIZE", "TIMEOUT"):
        monkeypatch.delenv(f"SUBTRANS_{name}", raising=False)
    return fake


@pytest.fixture
def movie(tmp_path: Path) -> Path:
    path = tmp_path / "movie.srt"
    blocks = [
        f"{number}\n00:00:0{number},000 --> 00:00:0{number},500\nrahasia {number}.\n"
        for number in range(1, 4)
    ]
    path.write_text("\n".join(blocks), encoding="utf-8")
    return path


def run(path: Path, *extra: str, model: bool = True) -> Result:
    args = ["translate", str(path), *(["--model", "m"] if model else []), *extra]
    return runner.invoke(cli.app, args)


def output_of(movie: Path) -> Path:
    return movie.with_name("movie.id.srt")


def test_translates_file(provider: FakeProvider, movie: Path) -> None:
    result = run(movie)
    assert result.exit_code == 0, result.output
    translated = parse(output_of(movie))
    assert translated.texts == ["ID rahasia 1.", "ID rahasia 2.", "ID rahasia 3."]
    assert translated.timings == parse(movie).timings
    assert provider.closed
    assert provider.settings is not None and provider.settings.batch_size == 10
    assert provider.settings.context_size == 0
    # Zero retry kali ini, dan sleep asli tidak pernah dipanggil.
    assert len(provider.calls) == 1


@pytest.mark.parametrize("extra,code", [((), 0), (("--target", "id"), 0), (("--target", "ja"), 2)])
def test_target(provider: FakeProvider, movie: Path, extra: tuple[str, ...], code: int) -> None:
    assert run(movie, *extra).exit_code == code
    assert output_of(movie).exists() is (code == 0)


def test_env_and_override(
    provider: FakeProvider, movie: Path, monkeypatch: pytest.MonkeyPatch
) -> None:
    monkeypatch.setenv("SUBTRANS_BATCH_SIZE", "2")
    monkeypatch.setenv("SUBTRANS_MODEL", "dari-env")
    assert run(movie, model=False).exit_code == 0
    assert provider.settings is not None
    assert (provider.settings.batch_size, provider.settings.model) == (2, "dari-env")
    assert [len(cues) for cues in provider.calls] == [2, 1]
    assert run(movie, "--batch-size", "3", "--force", model=False).exit_code == 0
    assert provider.settings.batch_size == 3


def test_missing_model(provider: FakeProvider, movie: Path) -> None:
    result = run(movie, model=False)
    assert result.exit_code == 2
    assert "model" in result.output
    assert provider.calls == []


@pytest.mark.parametrize("endpoint", ["file:///x", "http://user:s3cret@host:1"])
def test_bad_endpoint(provider: FakeProvider, movie: Path, endpoint: str) -> None:
    result = run(movie, "--endpoint", endpoint)
    assert result.exit_code == 2
    assert "endpoint" in result.output
    assert "s3cret" not in result.output


@pytest.mark.parametrize(
    "endpoint,warned", [("http://192.168.1.5:11434", True), ("http://localhost:11434", False)]
)
def test_remote_endpoint_warns(
    provider: FakeProvider, movie: Path, endpoint: str, warned: bool
) -> None:
    result = run(movie, "--endpoint", endpoint)
    assert result.exit_code == 0
    assert ("Peringatan" in result.output) is warned


@pytest.mark.parametrize("name", ["hilang.srt", "folder.srt", "catatan.txt"])
def test_bad_input(provider: FakeProvider, tmp_path: Path, name: str) -> None:
    (tmp_path / "folder.srt").mkdir()
    (tmp_path / "catatan.txt").write_text("x", encoding="utf-8")
    result = run(tmp_path / name)
    assert result.exit_code == 1
    assert "Error:" in result.output
    assert "Traceback" not in result.output


def test_failed_cue_is_reported(provider: FakeProvider, movie: Path) -> None:
    def translate(cues: list[Cue], context: list[str]) -> dict[int, str]:
        # Teks kosong ditolak validator, jadi cue 2 tidak pernah lolos.
        return {cue.id: "" if cue.id == 2 else f"ID {cue.text}" for cue in cues}

    provider.translate = translate  # type: ignore[method-assign]
    result = run(movie)
    assert result.exit_code == 0, result.output
    assert "1 cue tidak diterjemahkan" in result.output
    assert "dipertahankan): 2" in result.output
    assert parse(output_of(movie)).texts == ["ID rahasia 1.", "rahasia 2.", "ID rahasia 3."]


@pytest.mark.parametrize("error", [UnavailableError("mati"), FatalError("model tidak ada")])
def test_provider_errors(provider: FakeProvider, movie: Path, error: Exception) -> None:
    provider.error = error
    result = run(movie)
    assert result.exit_code == 1
    assert f"Error: {error}" in result.output
    assert "Traceback" not in result.output
    assert not output_of(movie).exists()
    assert provider.closed


def test_existing_output_skips_model(provider: FakeProvider, movie: Path) -> None:
    output_of(movie).write_text("lama", encoding="utf-8")
    result = run(movie)
    assert result.exit_code == 1
    assert "--force" in result.output
    assert provider.calls == []
    assert output_of(movie).read_text(encoding="utf-8") == "lama"


def test_ctrl_c(provider: FakeProvider, movie: Path) -> None:
    provider.error = KeyboardInterrupt()
    assert run(movie).exit_code == 130
    assert list(movie.parent.iterdir()) == [movie]


def test_verbose_log_has_no_dialog(
    provider: FakeProvider, movie: Path, caplog: pytest.LogCaptureFixture
) -> None:
    result = run(movie, "--verbose")
    assert result.exit_code == 0
    assert "run.done" in caplog.text
    assert "rahasia" not in caplog.text
    assert "rahasia" not in result.output


@pytest.mark.parametrize("dialog", ["a\tb", "a\x0bb", "a\n \nb"])
def test_source_oddities_do_not_fail_run(
    provider: FakeProvider, tmp_path: Path, dialog: str
) -> None:
    path = tmp_path / "movie.srt"
    path.write_text(f"1\n00:00:01,000 --> 00:00:02,000\n{dialog}\n", encoding="utf-8")
    result = run(path)
    assert result.exit_code == 0, result.output
    assert parse(output_of(path)).texts == [f"ID {parse(path).texts[0]}"]
