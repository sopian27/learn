"""Batch, konteks, retry, dan split. Tidak tahu apa pun tentang HTTP atau file."""

import logging
import time
from collections.abc import Callable
from dataclasses import dataclass, field

from subtitle_translator.errors import (
    InvalidResponseError,
    RetryableError,
    TranslationFailedError,
    UnavailableError,
)
from subtitle_translator.models import Cue
from subtitle_translator.pronouns import informal
from subtitle_translator.provider import LLMProvider
from subtitle_translator.sentences import group, join, split
from subtitle_translator.tags import peel, protect, restore, strip_placeholders
from subtitle_translator.validator import validate_batch

BACKOFF = (1, 2, 4)  # detik; jumlah percobaan = len(BACKOFF) + 1

logger = logging.getLogger(__name__)


@dataclass
class RunStats:
    batches: int = 0
    retries: int = 0
    splits: int = 0
    failed: list[int] = field(default_factory=list)  # cue yang tetap berisi teks asli


class Translator:
    def __init__(
        self,
        provider: LLMProvider,
        batch_size: int,
        context_size: int,
        sleep: Callable[[float], None] = time.sleep,
    ) -> None:
        self._provider = provider
        self._batch_size = batch_size
        self._context_size = context_size
        self._sleep = sleep
        self.stats = RunStats()
        self._last_failure = ""

    def translate(
        self, texts: list[str], on_progress: Callable[[int], None] = lambda n: None
    ) -> list[str]:
        protected = [protect(text) for text in texts]
        # id cue = posisi 1..n di file. Cue tanpa teks tidak dikirim ke model.
        cues = [
            Cue(id=number, text=text)
            for number, (text, _) in enumerate(protected, start=1)
            if strip_placeholders(text).strip()
        ]
        on_progress(len(texts) - len(cues))

        # Satu unit = satu kalimat (bisa beberapa cue), memakai id cue pertamanya.
        groups = {members[0].id: members for members in group(cues)}
        # Tag di tepi unit tidak ikut dikirim; dipasang lagi sesudah diterjemahkan.
        # Cue bertag tidak pernah digabung, jadi unit multi-cue tidak punya tepi.
        units: list[Cue] = []
        edges: dict[int, tuple[str, str]] = {}
        for number, members in groups.items():
            head, body, tail = peel(join(members).text)
            units.append(Cue(id=number, text=body))
            edges[number] = (head, tail)

        def on_done(done: list[Cue]) -> None:
            on_progress(sum(len(groups[unit.id]) for unit in done))

        result = list(texts)
        for start in range(0, len(units), self._batch_size):
            self.stats.batches += 1
            batch = units[start : start + self._batch_size]
            answer = self._batch(batch, protected, on_done)
            for number, text in answer.items():
                members = groups[number]
                head, tail = edges[number]
                for cue, part in zip(members, split(informal(text), members), strict=True):
                    result[cue.id - 1] = restore(head + part + tail, protected[cue.id - 1][1])
            self.stats.failed += [
                cue.id for unit in batch if unit.id not in answer for cue in groups[unit.id]
            ]
        # Tidak ada satu pun yang lolos: modelnya yang bermasalah, jangan tulis file.
        if cues and len(self.stats.failed) == len(cues):
            raise TranslationFailedError(self._last_failure)
        return result

    def _context(self, protected: list[tuple[str, list[str]]], first_id: int) -> list[str]:
        if self._context_size == 0:
            return []
        earlier = (strip_placeholders(text).strip() for text, _ in protected[: first_id - 1])
        return [text for text in earlier if text][-self._context_size :]

    def _batch(
        self,
        cues: list[Cue],
        protected: list[tuple[str, list[str]]],
        on_done: Callable[[list[Cue]], None],
    ) -> dict[int, str]:
        context = self._context(protected, cues[0].id)
        span = f"{cues[0].id}-{cues[-1].id}"
        attempts = len(BACKOFF) + 1
        for attempt in range(1, attempts + 1):
            try:
                answer = self._provider.translate(cues, context)
                validate_batch(cues, answer)
            except RetryableError as error:
                name = type(error).__name__
                if isinstance(error, InvalidResponseError):
                    logger.info("batch.invalid cues=%s reason=%s", span, error)
                if attempt < attempts:
                    self.stats.retries += 1
                    logger.info("batch.retry cues=%s attempt=%d error=%s", span, attempt, name)
                    self._sleep(BACKOFF[attempt - 1])
                    continue
                if isinstance(error, UnavailableError):
                    raise  # server mati: membelah batch tidak menolong
                if len(cues) > 1:
                    break
                self._last_failure = (
                    f"Gagal menerjemahkan cue {cues[0].id} sesudah {attempts} percobaan: {error}"
                )
                # Timeout bukan soal cue-nya: melanjutkan hanya mengulang tunggu yang sama.
                if not isinstance(error, InvalidResponseError):
                    raise TranslationFailedError(self._last_failure) from error
                logger.info("batch.skip cues=%s", span)
                on_done(cues)
                return {}  # tanpa jawaban: teks asli dipertahankan
            else:
                on_done(cues)
                return answer

        self.stats.splits += 1
        logger.info("batch.split cues=%s", span)
        middle = len(cues) // 2
        return {
            **self._batch(cues[:middle], protected, on_done),
            **self._batch(cues[middle:], protected, on_done),
        }
