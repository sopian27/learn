import pytest

from subtitle_translator.tags import protect, restore, strip_placeholders


@pytest.mark.parametrize(
    "text",
    [
        "<i>Hi</i>",
        r"{\an8}Top",
        '<font color="#ff0000">x</font>',
        "<i>a\nb</i>",
        "♪ lagu ♪",
        "مرحبا",
        "漢字",
        "😀",
        "I <3 you",
        "",
    ],
)
def test_round_trip(text: str) -> None:
    assert restore(*protect(text)) == text


def test_protect_numbers_in_order() -> None:
    assert protect("<i>Hi</i>") == ("⟦0⟧Hi⟦1⟧", ["<i>", "</i>"])


def test_strip() -> None:
    assert strip_placeholders("⟦0⟧Hi⟦1⟧").strip() == "Hi"
