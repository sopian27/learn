import pytest

from subtitle_translator.errors import InvalidResponseError
from subtitle_translator.models import Cue
from subtitle_translator.validator import validate_batch, validate_final

SENT = [Cue(id=1, text="⟦0⟧Hi⟦1⟧"), Cue(id=2, text="Bye")]
GOOD = {1: "⟦0⟧Hai⟦1⟧", 2: "Dah"}


def test_good_answer() -> None:
    validate_batch(SENT, GOOD)


@pytest.mark.parametrize(
    "answer",
    [
        {1: GOOD[1]},
        {**GOOD, 3: "x"},
        {1: GOOD[1], 9: "Dah"},
        {**GOOD, 2: ""},
        {**GOOD, 2: "   "},
        {**GOOD, 1: "Hai"},
        {**GOOD, 1: "⟦0⟧⟦0⟧Hai⟦1⟧"},
        {**GOOD, 1: "⟦1⟧Hai⟦0⟧"},
        {**GOOD, 2: "a --> b"},
        {**GOOD, 2: "a\n\nb"},
        {**GOOD, 2: "<b>Dah</b>"},
        {**GOOD, 2: "{x}Dah"},
        {**GOOD, 2: "Dah\x07"},
        {**GOOD, 2: "Dah\r"},
        {**GOOD, 2: r"a\Nb"},
        {**GOOD, 2: "⟦ Dah"},
    ],
)
def test_bad_answer(answer: dict[int, str]) -> None:
    with pytest.raises(InvalidResponseError):
        validate_batch(SENT, answer)


def test_arrow_allowed_when_source_has_it() -> None:
    validate_batch([Cue(id=1, text="go --> there")], {1: "ke --> sana"})


def test_error_has_no_dialog_text() -> None:
    with pytest.raises(InvalidResponseError) as error:
        validate_batch(SENT, {**GOOD, 2: "rahasia --> sekali"})
    assert "rahasia" not in str(error.value)
    assert "2" in str(error.value)


def test_final_match() -> None:
    validate_final([(1, 2), (3, 4)], [(1, 2), (3, 4)])


@pytest.mark.parametrize("output", [[(1, 2)], [(1, 2), (3, 5)], [(3, 4), (1, 2)]])
def test_final_mismatch(output: list[tuple[int, int]]) -> None:
    with pytest.raises(InvalidResponseError):
        validate_final([(1, 2), (3, 4)], output)


@pytest.mark.parametrize("source", ["a\tb", "a\x0bb", "a\x85b", "a\n \nb"])
def test_faithful_answer_keeps_source_oddities(source: str) -> None:
    validate_batch([Cue(id=1, text=source)], {1: source})


def test_same_answer_for_different_sentences_rejected() -> None:
    sent = [Cue(id=n, text=f"This is line {n}") for n in (1, 2, 3)]
    with pytest.raises(InvalidResponseError, match="sama"):
        validate_batch(sent, {1: "Anna?", 2: "Anna?", 3: "Anna?"})


@pytest.mark.parametrize(
    "sources",
    [
        ["Yes.", "Yeah.", "Yep."],  # balasan pendek wajar jadi sama
        ["I do not know.", "I do not know.", "I do not know."],
        ["I do not know.", "I really don't know."],
    ],
)
def test_legit_repeats_accepted(sources: list[str]) -> None:
    sent = [Cue(id=n, text=text) for n, text in enumerate(sources)]
    validate_batch(sent, {cue.id: "Sama." for cue in sent})


def test_moved_question_marks_rejected() -> None:
    sent = [Cue(id=1, text="Did you see"), Cue(id=2, text="the other one?")]
    with pytest.raises(InvalidResponseError, match="tanda tanya"):
        validate_batch(sent, {1: "Kamu lihat yang lain?", 2: "yang satunya"})


@pytest.mark.parametrize(
    "answer",
    [
        {1: "Kamu lihat", 2: "yang satunya?"},
        {1: "Kamu lihat?", 2: "yang satunya?"},  # satu beda saja masih diterima
        {1: "Kamu lihat", 2: '"yang satunya?"'},
    ],
)
def test_question_marks_accepted(answer: dict[int, str]) -> None:
    sent = [Cue(id=1, text="Did you see"), Cue(id=2, text="⟦0⟧the other one?⟦1⟧")]
    validate_batch(sent, {1: answer[1], 2: f"⟦0⟧{answer[2]}⟦1⟧"})


def test_placeholders_without_text_rejected() -> None:
    with pytest.raises(InvalidResponseError, match="teks kosong"):
        validate_batch(SENT, {**GOOD, 1: "⟦0⟧ ⟦1⟧"})
