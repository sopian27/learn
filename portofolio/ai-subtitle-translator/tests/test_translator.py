from collections.abc import Callable

import pytest

from subtitle_translator.errors import (
    FatalError,
    InvalidResponseError,
    RetryableError,
    TranslationFailedError,
    TranslatorError,
    UnavailableError,
)
from subtitle_translator.models import Cue
from subtitle_translator.translator import Translator

Behaviour = Callable[[list[Cue], int], dict[int, str]]


def echo(cues: list[Cue], call: int) -> dict[int, str]:
    return {cue.id: f"id:{cue.text}" for cue in cues}


class FakeProvider:
    def __init__(self, behaviour: Behaviour = echo) -> None:
        self.behaviour = behaviour
        self.calls: list[tuple[list[Cue], list[str]]] = []

    def translate(self, cues: list[Cue], context: list[str]) -> dict[int, str]:
        self.calls.append((cues, context))
        return self.behaviour(cues, len(self.calls))

    @property
    def sizes(self) -> list[int]:
        return [len(cues) for cues, _ in self.calls]


def failing(times: int, error: type[TranslatorError] = RetryableError) -> Behaviour:
    def behaviour(cues: list[Cue], call: int) -> dict[int, str]:
        if call <= times:
            raise error("gagal")
        return echo(cues, call)

    return behaviour


def make(
    provider: FakeProvider, batch_size: int = 20, context_size: int = 5
) -> tuple[Translator, list[float]]:
    sleeps: list[float] = []
    return Translator(provider, batch_size, context_size, sleep=sleeps.append), sleeps


def texts(count: int) -> list[str]:
    return [f"Cue {number}" for number in range(1, count + 1)]


def test_context_window() -> None:
    provider = FakeProvider()
    translator, _ = make(provider)
    result = translator.translate(texts(45))
    assert result == [f"id:Cue {number}" for number in range(1, 46)]
    assert provider.sizes == [20, 20, 5]
    assert provider.calls[0][1] == []
    assert provider.calls[1][1] == [f"Cue {number}" for number in range(16, 21)]
    assert translator.stats.batches == 3

    provider = FakeProvider()
    make(provider, context_size=0)[0].translate(texts(45))
    assert [context for _, context in provider.calls] == [[], [], []]


def test_context_skips_empty_and_tags() -> None:
    provider = FakeProvider()
    make(provider, batch_size=1, context_size=2)[0].translate(["<i>A</i>", "", "B", "C"])
    assert provider.calls[-1][1] == ["A", "B"]


@pytest.mark.parametrize(
    "count,size,sizes", [(3, 1, [1, 1, 1]), (20, 20, [20]), (21, 20, [20, 1]), (5, 100, [5])]
)
def test_batch_sizes(count: int, size: int, sizes: list[int]) -> None:
    provider = FakeProvider()
    make(provider, batch_size=size)[0].translate(texts(count))
    assert provider.sizes == sizes


def test_succeeds_on_fourth_attempt() -> None:
    translator, sleeps = make(FakeProvider(failing(3)))
    assert translator.translate(texts(2)) == ["id:Cue 1", "id:Cue 2"]
    assert sleeps == [1, 2, 4]
    assert (translator.stats.retries, translator.stats.splits) == (3, 0)


def too_big(cues: list[Cue], call: int) -> dict[int, str]:
    if len(cues) > 2:
        raise RetryableError("gagal")
    return echo(cues, call)


def test_split_after_four_failures() -> None:
    provider = FakeProvider(too_big)
    translator, _ = make(provider, batch_size=4)
    assert translator.translate(texts(4)) == [f"id:Cue {number}" for number in range(1, 5)]
    assert provider.sizes == [4, 4, 4, 4, 2, 2]
    assert translator.stats.splits == 1


def rejecting(bad: int, error: type[TranslatorError] = InvalidResponseError) -> Behaviour:
    def behaviour(cues: list[Cue], call: int) -> dict[int, str]:
        if any(cue.id == bad for cue in cues):
            raise error("gagal")
        return echo(cues, call)

    return behaviour


def test_rejected_cue_keeps_source_text() -> None:
    translator, _ = make(FakeProvider(rejecting(3)), batch_size=4)
    progress: list[int] = []
    source = ["Cue 1", "Cue 2", "<i>Cue 3</i>", "Cue 4"]
    result = translator.translate(source, progress.append)
    assert result == ["id:Cue 1", "id:Cue 2", "<i>Cue 3</i>", "id:Cue 4"]
    assert translator.stats.failed == [3]
    assert sum(progress) == 4


def test_rejected_sentence_reports_every_member() -> None:
    translator, _ = make(FakeProvider(rejecting(1)))
    result = translator.translate(["so we go", "to the beach.", "Bye."])
    assert result == ["so we go", "to the beach.", "id:Bye."]
    assert translator.stats.failed == [1, 2]


def test_every_cue_rejected_aborts() -> None:
    def behaviour(cues: list[Cue], call: int) -> dict[int, str]:
        raise InvalidResponseError("rusak")

    with pytest.raises(TranslationFailedError, match="cue 2.*rusak"):
        make(FakeProvider(behaviour))[0].translate(texts(2))


def test_single_cue_timeout_still_aborts() -> None:
    translator, _ = make(FakeProvider(rejecting(3, RetryableError)), batch_size=4)
    with pytest.raises(TranslationFailedError, match="cue 3"):
        translator.translate(texts(4))


def test_unavailable_never_splits() -> None:
    provider = FakeProvider(failing(99, UnavailableError))
    translator, _ = make(provider)
    with pytest.raises(UnavailableError):
        translator.translate(texts(4))
    assert provider.sizes == [4, 4, 4, 4]
    assert translator.stats.splits == 0


def test_fatal_is_not_retried() -> None:
    provider = FakeProvider(failing(99, FatalError))
    translator, sleeps = make(provider)
    with pytest.raises(FatalError):
        translator.translate(texts(4))
    assert (len(provider.calls), sleeps) == (1, [])


def test_invalid_answer_is_retried() -> None:
    def behaviour(cues: list[Cue], call: int) -> dict[int, str]:
        return {1: "satu"} if call == 1 else echo(cues, call)

    provider = FakeProvider(behaviour)
    assert make(provider)[0].translate(texts(2)) == ["id:Cue 1", "id:Cue 2"]
    assert len(provider.calls) == 2


def test_invalid_response_from_provider_splits() -> None:
    def behaviour(cues: list[Cue], call: int) -> dict[int, str]:
        if len(cues) > 1:
            raise InvalidResponseError("rusak")
        return echo(cues, call)

    assert make(FakeProvider(behaviour))[0].translate(texts(2)) == ["id:Cue 1", "id:Cue 2"]


def test_tags_and_empty_cues() -> None:
    provider = FakeProvider()
    result = make(provider)[0].translate(["<i>Hi</i>", "", "<i></i>"])
    assert result == ["<i>id:Hi</i>", "", "<i></i>"]
    assert provider.sizes == [1]
    assert provider.calls[0][0] == [Cue(id=1, text="Hi")]


@pytest.mark.parametrize(
    "source,sent,expected",
    [
        ("<i>thrives.</i>", "thrives.", "<i>id:thrives.</i>"),
        ("{\\an8}<i>Top\nline</i>", "Top\nline", "{\\an8}<i>id:Top\nline</i>"),
        ("<i>Hello</i> world", "Hello⟦1⟧ world", "<i>id:Hello</i> world"),
        ("Say <b>no</b> now", "Say ⟦0⟧no⟦1⟧ now", "id:Say <b>no</b> now"),
    ],
)
def test_edge_tags_never_reach_model(source: str, sent: str, expected: str) -> None:
    provider = FakeProvider()
    assert make(provider)[0].translate([source]) == [expected]
    assert provider.calls[0][0] == [Cue(id=1, text=sent)]


def test_nothing_to_translate() -> None:
    provider = FakeProvider()
    progress: list[int] = []
    assert make(provider)[0].translate(["", ""], progress.append) == ["", ""]
    assert (provider.calls, sum(progress)) == ([], 2)


def test_progress_totals_once() -> None:
    progress: list[int] = []
    translator, _ = make(FakeProvider(too_big), batch_size=4)
    translator.translate([*texts(4), "", *texts(3)], progress.append)
    assert sum(progress) == 8


def test_log_has_no_dialog(caplog: pytest.LogCaptureFixture) -> None:
    # Level logger paket bisa tertinggal WARNING dari test CLI yang jalan lebih dulu.
    caplog.set_level("INFO", logger="subtitle_translator")
    translator, _ = make(FakeProvider(too_big), batch_size=4)
    translator.translate(["rahasia."] * 4)
    assert "batch.retry" in caplog.text
    assert "batch.split" in caplog.text
    assert "rahasia" not in caplog.text


def test_sentence_fragments_sent_as_one_unit() -> None:
    def behaviour(batch: list[Cue], call: int) -> dict[int, str]:
        return {cue.id: "satu dua tiga empat" if cue.id == 1 else "Lima." for cue in batch}

    provider = FakeProvider(behaviour)
    progress: list[int] = []
    result = make(provider)[0].translate(["so we go", "to the beach.", "Bye."], progress.append)
    assert provider.calls[0][0] == [
        Cue(id=1, text="so we go to the beach."),
        Cue(id=3, text="Bye."),
    ]
    assert result == ["satu dua", "tiga empat", "Lima."]
    assert sum(progress) == 3


def test_formal_pronouns_made_informal() -> None:
    provider = FakeProvider(lambda batch, call: {cue.id: "Anda tahu saya." for cue in batch})
    assert make(provider)[0].translate(["You know me."]) == ["Kamu tahu aku."]
