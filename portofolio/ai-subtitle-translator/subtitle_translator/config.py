"""Konfigurasi satu run. Nilai salah ditolak sebelum file atau jaringan disentuh."""

import ipaddress
from typing import Literal
from urllib.parse import urlsplit

from pydantic import BaseModel, ConfigDict, Field, field_validator


class Settings(BaseModel):
    # URL bisa memuat password: jangan pernah dicetak balik di pesan error.
    model_config = ConfigDict(hide_input_in_errors=True)

    endpoint: str = "http://localhost:11434"
    model: str
    temperature: float = Field(0.2, ge=0, le=2)
    batch_size: int = Field(10, ge=1, le=100)
    context_size: int = Field(0, ge=0, le=50)
    timeout: float = Field(120, gt=0)
    target: Literal["id"] = "id"

    @field_validator("model")
    @classmethod
    def _model_not_blank(cls, value: str) -> str:
        if not value.strip():
            raise ValueError("model wajib diisi")
        return value.strip()

    @field_validator("endpoint")
    @classmethod
    def _http_without_userinfo(cls, value: str) -> str:
        try:
            parts = urlsplit(value)
            parts.port  # raise kalau port bukan angka
        except ValueError:
            # Pesan asli urllib bisa mengutip potongan URL, jadi diganti.
            raise ValueError("endpoint bukan URL yang valid") from None
        if parts.scheme not in ("http", "https") or not parts.hostname:
            raise ValueError("endpoint harus http:// atau https:// dengan nama host")
        if "@" in parts.netloc:
            raise ValueError("endpoint tidak boleh memuat user atau password")
        return value


def is_loopback(url: str) -> bool:
    host = urlsplit(url).hostname or ""
    if host == "localhost":
        return True
    try:
        return ipaddress.ip_address(host).is_loopback
    except ValueError:
        return False
