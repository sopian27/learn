from typing import Any

import pytest
from pydantic import ValidationError

from subtitle_translator.config import Settings, is_loopback


@pytest.mark.parametrize(
    "field,value",
    [
        ("batch_size", 1),
        ("batch_size", 100),
        ("context_size", 0),
        ("context_size", 50),
        ("temperature", 0),
        ("temperature", 2),
    ],
)
def test_limits_accepted(field: str, value: float) -> None:
    assert getattr(Settings(model="m", **{field: value}), field) == value


@pytest.mark.parametrize(
    "field,value",
    [
        ("batch_size", 0),
        ("batch_size", 101),
        ("context_size", -1),
        ("context_size", 51),
        ("temperature", -0.1),
        ("temperature", 2.1),
        ("timeout", 0),
        ("model", ""),
        ("model", "  "),
        ("target", "ja"),
        ("endpoint", "file:///x"),
        ("endpoint", "localhost:11434"),
        ("endpoint", "http://"),
        ("endpoint", "http://host:abc"),
    ],
)
def test_limits_rejected(field: str, value: Any) -> None:
    with pytest.raises(ValidationError):
        Settings(**{"model": "m", field: value})


@pytest.mark.parametrize(
    "endpoint",
    [
        "http://user:s3cret@host:1",
        "ftp://user:s3cret@host",
        "http://[::1:s3cret",
        "http://user:s3cret",  # lupa "@host": urlsplit membacanya sebagai port
    ],
)
def test_password_never_in_error(endpoint: str) -> None:
    with pytest.raises(ValidationError) as error:
        Settings(model="m", endpoint=endpoint)
    assert "s3cret" not in str(error.value)


def test_defaults() -> None:
    settings = Settings(model="m")
    assert settings.endpoint == "http://localhost:11434"
    assert (settings.temperature, settings.batch_size, settings.context_size) == (0.2, 10, 5)
    assert (settings.timeout, settings.target) == (120, "id")


@pytest.mark.parametrize(
    "url,expected",
    [
        ("http://localhost:11434", True),
        ("http://127.0.0.1", True),
        ("http://[::1]:11434", True),
        ("http://192.168.1.5", False),
        ("http://example.com", False),
    ],
)
def test_loopback(url: str, expected: bool) -> None:
    assert is_loopback(url) is expected
