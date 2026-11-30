"""Tag format disembunyikan dari model supaya tidak bisa diubah atau diterjemahkan."""

import re

TAG = re.compile(r"<[^<>]*>|\{[^{}]*\}")
PLACEHOLDER = re.compile(r"⟦(\d+)⟧")
EDGES = re.compile(r"((?:\s*⟦\d+⟧)*\s*)(.*?)(\s*(?:⟦\d+⟧\s*)*)", re.DOTALL)


def protect(text: str) -> tuple[str, list[str]]:
    tags: list[str] = []

    def replace(match: re.Match[str]) -> str:
        tags.append(match.group())
        return f"⟦{len(tags) - 1}⟧"

    return TAG.sub(replace, text), tags


def peel(text: str) -> tuple[str, str, str]:
    """Pisahkan placeholder di tepi: model kecil sering merusak tag pembungkus."""
    head, body, tail = EDGES.fullmatch(text).groups()
    return head, body, tail


def restore(text: str, tags: list[str]) -> str:
    return PLACEHOLDER.sub(lambda match: tags[int(match.group(1))], text)


def strip_placeholders(text: str) -> str:
    return PLACEHOLDER.sub("", text)
