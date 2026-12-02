"""AI endpoint still works with the Phase 3 models (no provider key configured -> graceful answer)."""
from tests.test_sync import post
from tests.conftest import gps


def test_ai_chat_without_keys_does_not_crash(client, device):
    post(client, device, "gps", "records", [gps(1)])
    r = client.post("/api/v1/ai/chat", json={"question": "Where was I today?"}, headers=device["headers"])
    assert r.status_code in (200, 502, 503)
    assert isinstance(r.get_json(), dict)


def test_ai_chat_requires_token_and_question(client, device):
    assert client.post("/api/v1/ai/chat", json={"question": "x"}).status_code == 401
    assert client.post("/api/v1/ai/chat", json={}, headers=device["headers"]).status_code == 400
