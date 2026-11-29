"""Hierarki error. Kelasnya menentukan reaksi: retry, split, atau berhenti."""


class TranslatorError(Exception):
    """Error yang dikenal; CLI menampilkan pesannya tanpa traceback."""


class InputError(TranslatorError):
    """File input tidak bisa dipakai."""


class OutputError(TranslatorError):
    """File output tidak bisa ditulis."""


class RetryableError(TranslatorError):
    """Dicoba ulang, lalu batch dibelah."""


class UnavailableError(RetryableError):
    """Server tidak melayani: dicoba ulang, tanpa membelah batch."""


class InvalidResponseError(RetryableError):
    """Jawaban model ditolak."""


class FatalError(TranslatorError):
    """Mencoba ulang tidak akan menolong."""


class TranslationFailedError(TranslatorError):
    """Satu cue tetap gagal sesudah semua percobaan."""
