import pytest

from subtitle_translator.pronouns import informal


@pytest.mark.parametrize(
    "text,expected",
    [
        ("Saya tidak tahu.", "Aku tidak tahu."),
        ("Kalau saya pergi,", "Kalau aku pergi,"),
        ("Anda yakin?", "Kamu yakin?"),
        ("Apa Anda yakin?", "Apa kamu yakin?"),
        ("Baik. Anda boleh pergi.", "Baik. Kamu boleh pergi."),
        ('"Anda siapa?"', '"Kamu siapa?"'),
        ("- Ya.\n- Anda yakin?", "- Ya.\n- Kamu yakin?"),
        ("⟦0⟧Anda⟦1⟧ benar.", "⟦0⟧Kamu⟦1⟧ benar."),
        ("<i>Anda benar.</i>", "<i>Kamu benar.</i>"),
        ("Ini milik\nAnda.", "Ini milik\nkamu."),
        ("SAYA DI SINI", "AKU DI SINI"),
    ],
)
def test_formal_pronouns_replaced(text: str, expected: str) -> None:
    assert informal(text) == expected


@pytest.mark.parametrize("text", ["Sayang sekali.", "hamba sahaya", "Andai saja.", "Andalan kita."])
def test_other_words_untouched(text: str) -> None:
    assert informal(text) == text
