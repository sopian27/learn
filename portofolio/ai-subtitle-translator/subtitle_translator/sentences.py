"""Gabungkan potongan kalimat sebelum diterjemahkan, lalu bagikan lagi ke cue asalnya.

Model yang menerima potongan kalimat cenderung menggabung atau menggesernya ke cue lain.
"""

from subtitle_translator.models import Cue
from subtitle_translator.tags import PLACEHOLDER

MAX_CUES = 4  # batas kalau tanda bacanya hilang dan semua baris tampak bersambung
LINE_WIDTH = 42
SENTENCE_END = (".", "!", "?", "…", ":", ";", "-", "—", "–")
CLOSERS = " \n\"'”’)]"
OPENERS = " \n\"'“‘(["


def group(cues: list[Cue]) -> list[list[Cue]]:
    groups: list[list[Cue]] = []
    for cue in cues:
        if groups and len(groups[-1]) < MAX_CUES and _continues(groups[-1][-1], cue):
            groups[-1].append(cue)
        else:
            groups.append([cue])
    return groups


def join(members: list[Cue]) -> Cue:
    if len(members) == 1:
        return members[0]
    return Cue(id=members[0].id, text=" ".join(" ".join(cue.text.split()) for cue in members))


def split(text: str, members: list[Cue]) -> list[str]:
    """Bagikan terjemahan sebanding dengan panjang tiap cue sumber, di batas kata."""
    if len(members) == 1:
        return [text]
    words = text.split()
    if len(words) < len(members):
        # Tampilkan utuh di semua cue; lebih baik daripada cue kosong atau run batal.
        return [text] * len(members)
    return [_wrap(part) for part in _cut(words, [len(cue.text) for cue in members])]


def _continues(first: Cue, second: Cue) -> bool:
    if second.id != first.id + 1 or not (_mergeable(first.text) and _mergeable(second.text)):
        return False
    head = first.text.rstrip(CLOSERS)
    if head.endswith(SENTENCE_END):
        return False
    return head.endswith(",") or second.text.lstrip(OPENERS)[:1].islower()


def _mergeable(text: str) -> bool:
    # shortcut: cue bertag tidak digabung karena nomor placeholder tiap cue mulai dari 0;
    # beri nomor ulang kalau file yang penuh <i> masih sering bergeser.
    if PLACEHOLDER.search(text) or "♪" in text:
        return False
    return not any(line.lstrip().startswith("-") for line in text.split("\n"))  # ganti pembicara


def _cut(words: list[str], weights: list[int]) -> list[str]:
    """Potong words menjadi len(weights) bagian tak kosong. Syarat: len(words) >= len(weights)."""
    ends = [len(" ".join(words[:count])) for count in range(len(words) + 1)]
    parts: list[str] = []
    start = 0
    for index in range(1, len(weights)):
        target = ends[-1] * sum(weights[:index]) / sum(weights)
        choices = range(start + 1, len(words) - (len(weights) - index) + 1)
        stop = min(choices, key=lambda count: abs(ends[count] - target))
        parts.append(" ".join(words[start:stop]))
        start = stop
    parts.append(" ".join(words[start:]))
    return parts


def _wrap(text: str) -> str:
    words = text.split()
    if len(text) <= LINE_WIDTH or len(words) < 2:
        return text
    return "\n".join(_cut(words, [1, 1]))
