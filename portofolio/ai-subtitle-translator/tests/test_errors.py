from subtitle_translator.errors import (
    FatalError,
    InputError,
    InvalidResponseError,
    OutputError,
    RetryableError,
    TranslationFailedError,
    TranslatorError,
    UnavailableError,
)


def test_hierarchy() -> None:
    assert issubclass(UnavailableError, RetryableError)
    assert issubclass(InvalidResponseError, RetryableError)
    assert not issubclass(FatalError, RetryableError)
    for cls in (InputError, OutputError, RetryableError, FatalError, TranslationFailedError):
        assert issubclass(cls, TranslatorError)
