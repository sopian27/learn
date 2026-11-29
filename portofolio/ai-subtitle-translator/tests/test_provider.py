import json
from collections.abc import Callable

import httpx
import pytest

from subtitle_translator.config import Settings
from subtitle_translator.errors import (
    FatalError,
    InvalidResponseError,
    RetryableError,
    UnavailableError,
)
from subtitle_translator.models import Cue
from subtitle_translator.provider import OllamaProvider

CUES = [Cue(id=1, text="Hi")]
Handler = Callable[[httpx.Request], httpx.Response]


def make(handler: Handler, **settings: object) -> OllamaProvider:
    return OllamaProvider(
        Settings(**{"model": "qwen", **settings}), transport=httpx.MockTransport(handler)
    )


def reply(content: str) -> Handler:
    return lambda request: httpx.Response(200, json={"message": {"content": content}})


def raising(error: type[httpx.TransportError]) -> Handler:
    def handler(request: httpx.Request) -> httpx.Response:
        raise error("boom", request=request)

    return handler


def status(code: int) -> Handler:
    return lambda request: httpx.Response(code, headers={"location": "http://lain/"})


GOOD = '{"items":[{"id":1,"text":"Hai"}]}'


def test_request_shape() -> None:
    requests: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        return reply(GOOD)(request)

    provider = make(handler)
    provider.translate(CUES, ["earlier"])

    request = requests[0]
    assert (request.method, request.url.path) == ("POST", "/api/chat")
    body = json.loads(request.content)
    assert body["model"] == "qwen"
    assert body["stream"] is False
    assert body["format"]["type"] == "object"
    assert body["options"] == {"temperature": 0.2, "num_ctx": 8192}
    assert body["messages"][0]["role"] == "system"
    assert json.loads(body["messages"][-1]["content"]) == {
        "context": ["earlier"],
        "items": [{"id": 1, "text": "Hi"}],
    }
    assert provider._client.trust_env is False
    assert provider._client.follow_redirects is False


def test_trailing_slash_endpoint() -> None:
    paths: list[str] = []

    def handler(request: httpx.Request) -> httpx.Response:
        paths.append(request.url.path)
        return reply(GOOD)(request)

    make(handler, endpoint="http://localhost:11434/").translate(CUES, [])
    assert paths == ["/api/chat"]


def test_parses_answer() -> None:
    assert make(reply(GOOD)).translate(CUES, []) == {1: "Hai"}


@pytest.mark.parametrize("error", [httpx.ReadTimeout, httpx.WriteTimeout])
def test_slow_model_is_retryable_not_unavailable(error: type[httpx.TransportError]) -> None:
    with pytest.raises(RetryableError) as raised:
        make(raising(error)).translate(CUES, [])
    assert not isinstance(raised.value, UnavailableError)


@pytest.mark.parametrize(
    "handler",
    [
        raising(httpx.ConnectError),
        raising(httpx.ConnectTimeout),
        raising(httpx.RemoteProtocolError),
        status(500),
        status(503),
    ],
)
def test_server_problem_is_unavailable(handler: Handler) -> None:
    with pytest.raises(UnavailableError, match="localhost"):
        make(handler).translate(CUES, [])


@pytest.mark.parametrize("code", [404, 400, 302])
def test_request_problem_is_fatal(code: int) -> None:
    with pytest.raises(FatalError, match=f"{code}.*qwen"):
        make(status(code)).translate(CUES, [])


@pytest.mark.parametrize(
    "handler",
    [
        lambda request: httpx.Response(200, text="bukan json"),
        lambda request: httpx.Response(200, json={}),
        reply("bukan json"),
        reply('{"hasil": []}'),
        reply('{"items":[{"id":"satu","text":"Hai"}]}'),
        reply('{"items":[{"id":1,"text":"a"},{"id":1,"text":"b"}]}'),
    ],
)
def test_bad_body_is_invalid_response(handler: Handler) -> None:
    with pytest.raises(InvalidResponseError):
        make(handler).translate(CUES, [])
