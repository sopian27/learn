"""Entry point CLI. Satu-satunya tempat yang merakit semua modul dan menentukan exit code."""

import logging
import sys
import time
from pathlib import Path
from typing import Annotated

import typer
from pydantic import ValidationError

from subtitle_translator.config import Settings, is_loopback
from subtitle_translator.errors import TranslatorError
from subtitle_translator.parser import parse, parse_text
from subtitle_translator.provider import OllamaProvider
from subtitle_translator.translator import Translator
from subtitle_translator.validator import validate_final
from subtitle_translator.writer import check_target, output_path, render, write

logger = logging.getLogger(__name__)

# show_locals mati: traceback bug tidak boleh mencetak dialog atau URL.
app = typer.Typer(add_completion=False, pretty_exceptions_show_locals=False)


@app.callback()
def main() -> None:
    """Terjemahkan subtitle .srt dengan model Ollama lokal."""


def make_provider(settings: Settings) -> OllamaProvider:
    return OllamaProvider(settings)


def _settings(**values: object) -> Settings:
    try:
        return Settings(**values)
    except ValidationError as error:
        for problem in error.errors():
            field = ".".join(str(part) for part in problem["loc"])
            typer.echo(f"Konfigurasi salah ({field}): {problem['msg']}", err=True)
        raise typer.Exit(2) from None


# Semua pesan ke stderr: stderr memakai backslashreplace, jadi nama file non-Latin
# tidak membuat konsol Windows yang di-redirect crash.
@app.command()
def translate(
    source: Annotated[Path, typer.Argument(help="File .srt sumber")],
    model: Annotated[str, typer.Option(envvar="SUBTRANS_MODEL", help="Nama model Ollama")] = "",
    endpoint: Annotated[
        str, typer.Option(envvar="SUBTRANS_ENDPOINT", help="URL Ollama")
    ] = "http://localhost:11434",
    temperature: Annotated[float, typer.Option(envvar="SUBTRANS_TEMPERATURE", help="0..2")] = 0.2,
    batch_size: Annotated[int, typer.Option(envvar="SUBTRANS_BATCH_SIZE", help="1..100")] = 10,
    context_size: Annotated[int, typer.Option(envvar="SUBTRANS_CONTEXT_SIZE", help="0..50")] = 0,
    timeout: Annotated[float, typer.Option(envvar="SUBTRANS_TIMEOUT", help="Detik")] = 120,
    target: Annotated[str, typer.Option(help="Bahasa tujuan, hanya 'id'")] = "id",
    force: Annotated[bool, typer.Option("--force", help="Timpa file output")] = False,
    verbose: Annotated[bool, typer.Option("--verbose", help="Log level INFO")] = False,
) -> None:
    """Terjemahkan SOURCE ke Bahasa Indonesia menjadi <nama>.id.srt."""
    logging.basicConfig(format="%(levelname)s %(name)s %(message)s")
    logging.getLogger("subtitle_translator").setLevel(logging.INFO if verbose else logging.WARNING)
    settings = _settings(
        endpoint=endpoint,
        model=model,
        temperature=temperature,
        batch_size=batch_size,
        context_size=context_size,
        timeout=timeout,
        target=target,
    )
    if not is_loopback(settings.endpoint):
        typer.echo(
            "Peringatan: endpoint bukan komputer ini. Dialog akan dikirim lewat jaringan.",
            err=True,
        )
    try:
        _run(source, settings, force)
    except TranslatorError as error:
        logger.info("run.failed type=%s source=%s", type(error).__name__, source)
        typer.echo(f"Error: {error}", err=True)
        raise typer.Exit(1) from None
    except KeyboardInterrupt:
        typer.echo("Dibatalkan.", err=True)
        raise typer.Exit(130) from None


def _run(source: Path, settings: Settings, force: bool) -> None:
    started = time.monotonic()
    target = output_path(source)
    check_target(target, force)  # sebelum memanggil model, supaya tidak buang waktu
    document = parse(source)
    provider = make_provider(settings)
    try:
        translator = Translator(provider, settings.batch_size, settings.context_size)
        with typer.progressbar(
            length=len(document.texts), label="Menerjemahkan", file=sys.stderr
        ) as bar:
            texts = translator.translate(document.texts, bar.update)
    finally:
        provider.close()
    content = render(document, texts)
    validate_final(document.timings, parse_text(content).timings)
    write(target, content, force)
    logger.info(
        "run.done source=%s cues=%d batches=%d retries=%d splits=%d failed=%d seconds=%.1f",
        source,
        len(texts),
        translator.stats.batches,
        translator.stats.retries,
        translator.stats.splits,
        len(translator.stats.failed),
        time.monotonic() - started,
    )
    if failed := translator.stats.failed:
        typer.echo(
            f"Peringatan: {len(failed)} cue tidak diterjemahkan (teks asli dipertahankan): "
            f"{', '.join(map(str, failed))}",
            err=True,
        )
    typer.echo(f"Selesai: {target}", err=True)
