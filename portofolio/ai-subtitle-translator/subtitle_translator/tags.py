"""Tag format disembunyikan dari model supaya tidak bisa diubah atau diterjemahkan."""

import re

TAG = re.compile(r"<[^<>]*>|\{[^{}]*\}")
PLACEHOLDER = re.compile(r"⟦(\d+)⟧")


def protect(text: str) -> tuple[str, list[str]]:
    tags: list[str] = []

    def replace(match: re.Match[str]) -> str:
        tags.append(match.group())
        return f"⟦{len(tags) - 1}⟧"

    return TAG.sub(replace, text), tags


def restore(text: str, tags: list[str]) -> str:
    return PLACEHOLDER.sub(lambda match: tags[int(match.group(1))], text)


def strip_placeholders(text: str) -> str:
    return PLACEHOLDER.sub("", text)
