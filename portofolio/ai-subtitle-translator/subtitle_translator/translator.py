"""Batch, konteks, retry, dan split. Tidak tahu apa pun tentang HTTP atau file."""

import logging
import time
from collections.abc import Callable
from dataclasses import dataclass

from subtitle_translator.errors import (
    InvalidResponseError,
    RetryableError,
    TranslationFailedError,
    UnavailableError,
)
from subtitle_translator.models import Cue
from subtitle_translator.provider import LLMProvider
from subtitle_translator.tags import protect, restore, strip_placeholders
from subtitle_translator.validator import validate_batch

BACKOFF = (1, 2, 4)  # detik; jumlah percobaan = len(BACKOFF) + 1

logger = logging.getLogger(__name__)


@dataclass
class RunStats:
    batches: int = 0
    retries: int = 0
    splits: int = 0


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

        result = list(texts)
        for start in range(0, len(cues), self._batch_size):
            self.stats.batches += 1
            batch = cues[start : start + self._batch_size]
            answer = self._batch(batch, protected, on_progress)
            for number, text in answer.items():
                result[number - 1] = restore(text, protected[number - 1][1])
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
        on_progress: Callable[[int], None],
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
                if len(cues) == 1:
                    raise TranslationFailedError(
                        f"Gagal menerjemahkan cue {cues[0].id} sesudah {attempts} percobaan: "
                        f"{error}"
                    ) from error
                break
            else:
                on_progress(len(cues))
                return answer

        self.stats.splits += 1
        logger.info("batch.split cues=%s", span)
        middle = len(cues) // 2
        return {
            **self._batch(cues[:middle], protected, on_progress),
            **self._batch(cues[middle:], protected, on_progress),
        }
