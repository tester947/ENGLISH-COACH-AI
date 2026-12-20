import io
import json
import os
import tempfile
import wave

os.environ["EC_DATA_DIR"] = tempfile.mkdtemp()
os.environ["EC_FREE_SECONDS"] = "30"

import pytest
from fastapi.testclient import TestClient

from app import main
from app.ai import asr, llm, evaluator

client = TestClient(main.app)


def fake_chat(messages, json_mode=True):
    learner = messages[-1]["content"]
    if "since two years" in learner:
        return json.dumps({
            "answer": "Good try! Say: I have been working here for two years. What do you enjoy most about your work?",
            "is_correct": False, "correction": "I have been working here for two years.",
            "explanation": "Use the present perfect continuous with 'for' + a duration.",
            "natural_alternative": "I've worked here for two years.",
            "next_question": "What do you enjoy most about your work?", "mistake_tags": ["tense", "preposition"]})
    return json.dumps({"answer": "Great! Tell me more.", "is_correct": True, "correction": learner,
                       "explanation": "", "natural_alternative": learner, "next_question": "Tell me more.", "mistake_tags": []})


@pytest.fixture(autouse=True)
def fakes(monkeypatch):
    monkeypatch.setattr(llm, "_chat", fake_chat)
    monkeypatch.setattr(asr, "model_status", lambda: "ready")
    monkeypatch.setattr(asr, "transcribe", lambda path: "I am working here since two years.")


def pair() -> dict:
    code = client.post("/v1/pair/start").json()["code"]
    r = client.post("/v1/pair/confirm", json={"code": code, "device_id": os.urandom(4).hex(), "device_name": "Test"})
    assert r.status_code == 200
    return {"Authorization": f"Bearer {r.json()['token']}"}


def wav_bytes(seconds=2.0):
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000)
        w.writeframes(b"\x00\x00" * int(16000 * seconds))
    return buf.getvalue()


def test_health():
    r = client.get("/health")
    assert r.status_code == 200 and r.json()["status"] == "ok"


def test_ai_requires_pairing():
    assert client.post("/v1/ai/chat", json={"conversation_id": "x", "message": "hi"}).status_code == 401
    assert client.post("/v1/ai/chat", json={"conversation_id": "x", "message": "hi"},
                       headers={"Authorization": "Bearer nope"}).status_code == 401


def test_bad_code_rejected_and_code_single_use():
    assert client.post("/v1/pair/confirm", json={"code": "ZZZZZZ", "device_id": "a"}).status_code == 403
    code = client.post("/v1/pair/start").json()["code"]
    assert client.post("/v1/pair/confirm", json={"code": code, "device_id": "b"}).status_code == 200
    assert client.post("/v1/pair/confirm", json={"code": code, "device_id": "c"}).status_code == 403


def test_chat_correction_and_usage():
    h = pair()
    r = client.post("/v1/ai/chat", headers=h, json={"conversation_id": "c1", "category": "job", "level": "beginner",
                                                    "message": "I am working here since two years."})
    body = r.json()
    assert r.status_code == 200
    assert body["is_correct"] is False
    assert body["correction"] == "I have been working here for two years."
    assert "tense" in body["mistake_tags"]
    assert body["usage_seconds_remaining"] == 20
    assert client.get("/v1/mistakes", headers=h).json()[0]["tag"] == "tense"


def test_transcribe_and_limit_enforced():
    h = pair()
    r = client.post("/v1/ai/transcribe", headers=h, files={"audio": ("t.wav", wav_bytes(2), "audio/wav")})
    assert r.status_code == 200 and r.json()["text"]
    assert r.json()["usage_seconds_remaining"] == 28
    # exhaust free allowance (30 s): 3 typed turns of 10 s
    for _ in range(3):
        client.post("/v1/ai/chat", headers=h, json={"conversation_id": "c2", "message": "Hello there."})
    r = client.post("/v1/ai/chat", headers=h, json={"conversation_id": "c2", "message": "Hello again."})
    assert r.status_code == 429


def test_transcribe_rejects_non_wav_and_long_audio():
    h = pair()
    assert client.post("/v1/ai/transcribe", headers=h, files={"audio": ("t.mp3", b"ID3....", "audio/mpeg")}).status_code == 415
    assert client.post("/v1/ai/transcribe", headers=h, files={"audio": ("t.wav", wav_bytes(40), "audio/wav")}).status_code == 413


def test_premium_raises_allowance():
    h = pair()
    assert client.get("/v1/usage", headers=h).json()["seconds_limit"] == 30
    client.post("/v1/entitlement", headers=h, json={"premium": True, "purchase_token": "tok"})
    u = client.get("/v1/usage", headers=h).json()
    assert u["plan"] == "premium" and u["seconds_limit"] == 1800


def test_revoke_blocks_device():
    h = pair()
    pair_id = main.db.connect().execute("SELECT id FROM device_pairs ORDER BY id DESC LIMIT 1").fetchone()["id"]
    client.post(f"/admin/revoke/{pair_id}")
    assert client.get("/v1/usage", headers=h).status_code == 401


def test_evaluator():
    r = evaluator.evaluate("I would like to order a dosa.", "I would like order a dose")
    statuses = {w["word"]: w["status"] for w in r["words"]}
    assert statuses["to"] == "missing" and statuses["dosa"] == "unclear" and statuses["order"] == "ok"
    assert 0 < r["score"] < 100
    assert evaluator.evaluate("Hello there", "hello there")["score"] == 100


def test_admin_page():
    r = client.get("/admin")
    assert r.status_code == 200 and "Pair a phone" in r.text


def test_llm_parse_fallback():
    out = llm._parse("not json at all", "I go home")
    assert out.answer == "not json at all" and out.is_correct
