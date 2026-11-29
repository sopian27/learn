import pytest

from subtitle_translator.models import Cue
from subtitle_translator.sentences import group, join, split


def cues(*texts: str) -> list[Cue]:
    return [Cue(id=number, text=text) for number, text in enumerate(texts, start=1)]


def sizes(*texts: str) -> list[int]:
    return [len(members) for members in group(cues(*texts))]


@pytest.mark.parametrize(
    "texts",
    [
        ("Didn't they have a famine", "and the British exporting\nall their other food?"),
        ("If you suffered a violent death,", "Please reach out."),
        ('he said "wait', 'for me" and left.'),
    ],
)
def test_unfinished_sentence_is_joined(texts: tuple[str, str]) -> None:
    assert sizes(*texts) == [2]


@pytest.mark.parametrize(
    "texts",
    [
        ("Anna?", "and then"),  # kalimat sudah selesai
        ("Eternity is eternity.", "it is forever."),
        ('He said "go."', "and left."),
        ("the captain of--", "all of it"),
        ("No selling", "Something strong, please."),  # kalimat baru, tanpa koma
        ("- We lost him,", "but you found me."),  # dua pembicara
        ("so we go", "- and then\n- what?"),
        ("⟦0⟧so we go", "to the beach⟦1⟧"),  # nomor placeholder akan bentrok
        ("♪ so we go", "to the beach ♪"),
    ],
)
def test_other_cues_stay_apart(texts: tuple[str, str]) -> None:
    assert sizes(*texts) == [1, 1]


def test_group_is_capped_and_needs_adjacent_cues() -> None:
    assert sizes(*["and then"] * 6) == [4, 2]
    gap = [Cue(id=1, text="so we go"), Cue(id=3, text="to the beach")]
    assert [len(members) for members in group(gap)] == [1, 1]


def test_join() -> None:
    members = cues("you overstay\nyour welcome,", "or you try switching,")
    assert join(members) == Cue(id=1, text="you overstay your welcome, or you try switching,")
    single = cues("two\nlines")
    assert join(single) == single[0]


def test_split_follows_source_lengths() -> None:
    members = cues("a long first part here", "short")
    assert split("satu dua tiga empat lima enam", members) == ["satu dua tiga empat lima", "enam"]


def test_split_keeps_every_word_and_no_cue_empty() -> None:
    members = cues("x", "a very much longer second part", "y")
    parts = split("satu dua tiga", members)
    assert parts == ["satu", "dua", "tiga"]


def test_split_repeats_text_when_too_few_words() -> None:
    assert split("Ya.", cues("so we go", "to the beach")) == ["Ya.", "Ya."]


def test_split_wraps_long_part() -> None:
    members = cues("a" * 60, "b" * 6)
    first, second = split("kata " * 14 + "akhir", members)
    assert first.count("\n") == 1
    assert all(len(line) <= 42 for line in first.split("\n"))
    assert "\n" not in second


def test_single_cue_is_untouched() -> None:
    assert split("baris satu\nbaris dua", cues("x")) == ["baris satu\nbaris dua"]
