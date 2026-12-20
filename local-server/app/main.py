"""English Coach AI – local AI server for the user's own Windows PC.

Run:  uvicorn app.main:app --host 0.0.0.0 --port 8000
Admin page (PC only): http://127.0.0.1:8000/admin
"""
from __future__ import annotations

import html
import logging
import uuid
from pathlib import Path

from fastapi import BackgroundTasks, Depends, FastAPI, File, HTTPException, Request, UploadFile
from fastapi.concurrency import run_in_threadpool
from fastapi.responses import FileResponse, HTMLResponse, RedirectResponse
from pydantic import BaseModel, Field

from . import db, play_verify, usage
from .ai import asr, evaluator, llm, tts
from .config import settings
from .security import Device, confirm_pairing, new_pairing_code, require_device, require_local, revoke

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("english_coach")

app = FastAPI(title="English Coach Local API", version=settings.version, docs_url=None, redoc_url=None)
db.init()


# ------------------------------------------------------------------ schemas
class PairConfirm(BaseModel):
    code: str = Field(min_length=4, max_length=12)
    device_id: str = Field(min_length=1, max_length=100)
    device_name: str = Field(default="Android phone", max_length=100)


class ChatRequest(BaseModel):
    conversation_id: str = Field(min_length=1, max_length=64)
    category: str = Field(default="daily-life", max_length=40)
    level: str = Field(default="beginner", max_length=20)
    lesson_id: str | None = Field(default=None, max_length=80)
    message: str = Field(min_length=1, max_length=settings.max_message_chars)
    mode: str = Field(default="tutor", pattern="^(tutor|roleplay)$")
    scenario: str | None = Field(default=None, max_length=300)
    audio_seconds: float = Field(default=0, ge=0, le=60)


class CorrectRequest(BaseModel):
    text: str = Field(min_length=1, max_length=settings.max_message_chars)
    level: str = "beginner"


class SpeakRequest(BaseModel):
    text: str = Field(min_length=1, max_length=800)


class EvaluateRequest(BaseModel):
    target: str = Field(min_length=1, max_length=300)
    transcript: str = Field(default="", max_length=600)
    level: str = "beginner"


class EntitlementRequest(BaseModel):
    premium: bool
    product_id: str = Field(default="premium_monthly", max_length=100)
    purchase_token: str | None = Field(default=None, max_length=1000)
    package_name: str | None = Field(default=None, max_length=200)


# ------------------------------------------------------------------ public
@app.get("/health")
def health():
    return {
        "status": "ok",
        "version": settings.version,
        "models": {"llm": llm.model_status(), "asr": asr.model_status(), "tts": tts.model_status()},
    }


@app.post("/v1/pair/start", dependencies=[Depends(require_local)])
def pair_start():
    code, ttl = new_pairing_code()
    return {"code": code, "expires_in": ttl}


@app.post("/v1/pair/confirm")
def pair_confirm(req: PairConfirm):
    token, user_id = confirm_pairing(req.code, req.device_id, req.device_name)
    log.info("Paired device %s (user %s)", req.device_name, user_id)
    return {"token": token, "user_id": user_id}


CATEGORIES = [{"slug": k, "title": v, "starter": k in ("job", "travel", "daily-life")} for k, v in llm.CATEGORY_TITLES.items()]


@app.get("/v1/categories")
def categories(device: Device = Depends(require_device)):
    premium = usage.is_premium(device.user_id)
    return [{**c, "accessible": premium or c["starter"]} for c in CATEGORIES]


@app.get("/v1/plans")
def plans(device: Device = Depends(require_device)):
    premium = usage.is_premium(device.user_id)
    return [{"duration_days": 30, "accessible": True, "free_preview_days": None if premium else 7},
            {"duration_days": 45, "accessible": premium}]


@app.get("/v1/lessons/{lesson_id}")
def lesson(lesson_id: str, device: Device = Depends(require_device)):
    # Lesson content ships inside the Android app so it works offline; the PC only adds AI.
    raise HTTPException(404, "Lesson content is bundled in the app.")


# ------------------------------------------------------------------ AI
def _history(conversation_id: str, user_id: int, category: str, level: str) -> list[dict]:
    with db.tx() as c:
        c.execute("INSERT OR IGNORE INTO conversations(id, user_id, category, level) VALUES (?,?,?,?)",
                  (conversation_id, user_id, category, level))
        own = c.execute("SELECT user_id FROM conversations WHERE id = ?", (conversation_id,)).fetchone()
        if own["user_id"] != user_id:
            raise HTTPException(403, "Conversation belongs to another user")
        rows = c.execute("SELECT role, text FROM conversation_turns WHERE conversation_id = ? ORDER BY id DESC LIMIT 6",
                         (conversation_id,)).fetchall()
    return [dict(r) for r in reversed(rows)]


def _save_turns(conversation_id: str, user_id: int, learner: str, out: llm.TutorOutput):
    with db.tx() as c:
        c.execute("INSERT INTO conversation_turns(conversation_id, role, text) VALUES (?,?,?)", (conversation_id, "learner", learner))
        c.execute("INSERT INTO conversation_turns(conversation_id, role, text) VALUES (?,?,?)", (conversation_id, "tutor", out.answer))
        if not out.is_correct and out.correction:
            row = c.execute("SELECT id FROM mistakes WHERE user_id = ? AND lower(correction) = lower(?)", (user_id, out.correction)).fetchone()
            if row:
                c.execute("UPDATE mistakes SET repeat_count = repeat_count + 1 WHERE id = ?", (row["id"],))
            else:
                c.execute("INSERT INTO mistakes(user_id, original_text, correction, tag) VALUES (?,?,?,?)",
                          (user_id, learner, out.correction, (out.mistake_tags or ["grammar"])[0]))


@app.post("/v1/ai/chat")
async def chat(req: ChatRequest, device: Device = Depends(require_device)):
    usage.ensure_available(device.user_id)
    history = _history(req.conversation_id, device.user_id, req.category, req.level)
    try:
        out = await run_in_threadpool(llm.tutor_reply, req.message, req.level, req.category, history,
                                      req.mode, req.scenario, req.lesson_id)
    except HTTPException:
        raise
    except Exception as exc:
        log.warning("LLM failure: %s", exc)
        raise HTTPException(503, "Local AI is temporarily unavailable. Is Ollama running on the PC?")
    _save_turns(req.conversation_id, device.user_id, req.message, out)
    # Audio turns were already charged at /transcribe; typed turns cost a flat amount.
    remaining = usage.charge(device.user_id, 0 if req.audio_seconds > 0 else settings.text_turn_seconds)
    return {
        "answer": out.answer,
        "correction": out.correction,
        "explanation": out.explanation,
        "natural_alternative": out.natural_alternative,
        "next_question": out.next_question,
        "mistake_tags": out.mistake_tags,
        "is_correct": out.is_correct,
        "usage_seconds_remaining": remaining,
    }


@app.post("/v1/ai/correct")
async def correct(req: CorrectRequest, device: Device = Depends(require_device)):
    usage.ensure_available(device.user_id)
    try:
        out = await run_in_threadpool(llm.correct_only, req.text, req.level)
    except Exception:
        raise HTTPException(503, "Local AI is temporarily unavailable.")
    remaining = usage.charge(device.user_id, settings.text_turn_seconds)
    return {**out.model_dump(), "usage_seconds_remaining": remaining}


ALLOWED_AUDIO = {"audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave", "application/octet-stream"}


@app.post("/v1/ai/transcribe")
async def transcribe(audio: UploadFile = File(...), device: Device = Depends(require_device)):
    usage.ensure_available(device.user_id)
    if (audio.content_type or "").lower() not in ALLOWED_AUDIO:
        raise HTTPException(415, "Send 16 kHz mono WAV audio.")
    data = await audio.read(settings.max_audio_bytes + 1)
    if len(data) > settings.max_audio_bytes:
        raise HTTPException(413, "Audio too large. Keep turns under 30 seconds.")
    if data[:4] != b"RIFF" or data[8:12] != b"WAVE":
        raise HTTPException(415, "Audio must be WAV.")
    tmp = settings.tmp_dir / f"{uuid.uuid4().hex}.wav"
    try:
        tmp.write_bytes(data)
        try:
            duration = asr.wav_duration(tmp)
        except Exception:
            raise HTTPException(415, "Unreadable WAV file.")
        if duration > settings.max_audio_seconds:
            raise HTTPException(413, "Audio too long. Keep turns under 30 seconds.")
        try:
            text = await run_in_threadpool(asr.transcribe, tmp)
        except RuntimeError as exc:
            raise HTTPException(503, str(exc))
    finally:
        tmp.unlink(missing_ok=True)  # never keep raw audio
    remaining = usage.charge(device.user_id, duration)
    return {"text": text, "duration_seconds": round(duration, 2), "usage_seconds_remaining": remaining}


@app.post("/v1/ai/speak")
async def speak(req: SpeakRequest, background: BackgroundTasks, device: Device = Depends(require_device)):
    out = settings.tmp_dir / f"tts-{uuid.uuid4().hex}.wav"
    try:
        await run_in_threadpool(tts.synthesize, req.text, out)
    except RuntimeError as exc:
        out.unlink(missing_ok=True)
        raise HTTPException(503, str(exc))
    background.add_task(lambda: out.unlink(missing_ok=True))
    return FileResponse(out, media_type="audio/wav", filename="tutor.wav")


@app.post("/v1/ai/evaluate")
def evaluate(req: EvaluateRequest, device: Device = Depends(require_device)):
    return evaluator.evaluate(req.target, req.transcript)


# ------------------------------------------------------------------ learner data
@app.get("/v1/usage")
def get_usage(device: Device = Depends(require_device)):
    return usage.summary(device.user_id)


@app.post("/v1/entitlement")
def entitlement(req: EntitlementRequest, device: Device = Depends(require_device)):
    verified = None
    premium = req.premium
    if req.premium and req.purchase_token:
        verified = play_verify.verify(req.purchase_token, req.package_name)
        if verified is False:
            premium = False
    with db.tx() as c:
        c.execute("UPDATE users SET premium = ?, premium_verified = ?, premium_checked_at = datetime('now') WHERE id = ?",
                  (1 if premium else 0, 1 if verified else 0, device.user_id))
    return {"premium": premium, "verified": bool(verified)}


@app.get("/v1/progress")
def get_progress(device: Device = Depends(require_device)):
    with db.tx() as c:
        row = c.execute("SELECT payload_json, updated_at FROM progress_sync WHERE user_id = ?", (device.user_id,)).fetchone()
    return {"payload": row["payload_json"] if row else None, "updated_at": row["updated_at"] if row else None}


@app.post("/v1/progress")
async def post_progress(request: Request, device: Device = Depends(require_device)):
    body = await request.body()
    if len(body) > 512 * 1024:
        raise HTTPException(413, "Progress payload too large")
    with db.tx() as c:
        c.execute("""INSERT INTO progress_sync(user_id, payload_json) VALUES (?, ?)
                     ON CONFLICT(user_id) DO UPDATE SET payload_json = excluded.payload_json, updated_at = CURRENT_TIMESTAMP""",
                  (device.user_id, body.decode("utf-8", "replace")))
    return {"ok": True}


@app.get("/v1/mistakes")
def mistakes(device: Device = Depends(require_device)):
    with db.tx() as c:
        rows = c.execute("SELECT original_text, correction, tag, repeat_count, created_at FROM mistakes WHERE user_id = ? ORDER BY id DESC LIMIT 200",
                         (device.user_id,)).fetchall()
    return [dict(r) for r in rows]


@app.delete("/v1/me")
def delete_me(device: Device = Depends(require_device)):
    """Delete the learner's transcripts, mistakes, usage and progress on the PC."""
    uid = device.user_id
    with db.tx() as c:
        c.execute("DELETE FROM conversation_turns WHERE conversation_id IN (SELECT id FROM conversations WHERE user_id = ?)", (uid,))
        c.execute("DELETE FROM conversations WHERE user_id = ?", (uid,))
        c.execute("DELETE FROM mistakes WHERE user_id = ?", (uid,))
        c.execute("DELETE FROM progress_sync WHERE user_id = ?", (uid,))
    return {"deleted": True}


# ------------------------------------------------------------------ admin (PC only)
@app.get("/v1/admin/models", dependencies=[Depends(require_local)])
def admin_models():
    def info(path: str):
        p = Path(path) if path else None
        return {"path": path, "exists": bool(p and p.exists()), "size_mb": round(p.stat().st_size / 1e6, 1) if p and p.exists() else 0}
    return {
        "llm": {"model": settings.llm_model, "status": llm.model_status(), "ollama": settings.ollama_host},
        "asr": {"status": asr.model_status(), "binary": settings.whisper_bin, **info(settings.whisper_model)},
        "tts": {"status": tts.model_status(), "binary": settings.piper_bin, **info(settings.piper_voice)},
    }


@app.get("/", include_in_schema=False)
def root():
    return RedirectResponse("/admin")


@app.get("/admin", response_class=HTMLResponse, dependencies=[Depends(require_local)])
def admin(code: str | None = None):
    models = admin_models()
    with db.tx() as c:
        devices = c.execute("""SELECT d.id, d.device_name, d.created_at, d.last_seen_at, d.user_id, u.premium,
                               COALESCE(du.ai_seconds_used, 0) AS used
                               FROM device_pairs d JOIN users u ON u.id = d.user_id
                               LEFT JOIN daily_usage du ON du.user_id = d.user_id AND du.date = ?
                               WHERE d.revoked_at IS NULL ORDER BY d.id DESC""", (db.today(),)).fetchall()
    import socket
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("10.255.255.255", 1))
        lan_ip = s.getsockname()[0]
        s.close()
    except Exception:
        lan_ip = "your-PC-IP"
    e = html.escape
    badge = lambda st: f'<span class="b {"ok" if st == "ready" else "bad"}">{e(st)}</span>'
    rows = "".join(
        f"<tr><td>{e(d['device_name'] or '')}</td><td>{e(d['created_at'] or '')}</td><td>{e(d['last_seen_at'] or '-')}</td>"
        f"<td>{'Premium' if d['premium'] else 'Free'}</td><td>{d['used'] // 60} min</td>"
        f"<td><form method='post' action='/admin/revoke/{d['id']}'><button>Revoke</button></form></td></tr>"
        for d in devices) or "<tr><td colspan=6>No paired phones yet.</td></tr>"
    code_html = (f"<div class='code'>{e(code)}</div><p>Valid for 5 minutes. In the app: Profile → Local PC pairing → "
                 f"address <b>{e(lan_ip)}:{settings.port}</b> and this code.</p>") if code else ""
    return f"""<!doctype html><html><head><meta charset=utf-8><title>English Coach – PC admin</title>
<meta http-equiv="refresh" content="60">
<style>body{{font-family:Segoe UI,Arial,sans-serif;max-width:860px;margin:30px auto;color:#0d2c6c;background:#f5f7fb}}
.card{{background:#fff;border-radius:14px;padding:18px 22px;margin:14px 0;box-shadow:0 1px 3px #0002}}
.b{{padding:2px 10px;border-radius:12px;font-size:13px}}.ok{{background:#d8f3e3;color:#1e7a46}}.bad{{background:#fdebd0;color:#9a5b00}}
.code{{font-size:44px;letter-spacing:10px;font-weight:700;color:#2f6bff}}button{{background:#2f6bff;color:#fff;border:0;border-radius:8px;padding:8px 14px;cursor:pointer}}
table{{width:100%;border-collapse:collapse}}td,th{{text-align:left;padding:6px;border-bottom:1px solid #eee}}</style></head><body>
<h1>English Coach AI – PC admin</h1>
<div class=card><h3>Pair a phone</h3><form method=post action="/admin/pair"><button>New pairing code</button></form>{code_html}
<p>Server address for phones on this Wi-Fi: <b>{e(lan_ip)}:{settings.port}</b></p></div>
<div class=card><h3>Models</h3>
<p>LLM ({e(models['llm']['model'])}): {badge(models['llm']['status'])}</p>
<p>Speech-to-text (whisper.cpp): {badge(models['asr']['status'])} {e(models['asr']['path'] or 'EC_WHISPER_MODEL not set')} {models['asr']['size_mb']} MB</p>
<p>Voice (Piper): {badge(models['tts']['status'])} {e(models['tts']['path'] or 'EC_PIPER_VOICE not set')} {models['tts']['size_mb']} MB</p></div>
<div class=card><h3>Paired phones</h3><table><tr><th>Device</th><th>Paired</th><th>Last seen</th><th>Plan</th><th>AI today</th><th></th></tr>{rows}</table></div>
</body></html>"""


@app.post("/admin/pair", dependencies=[Depends(require_local)])
def admin_pair():
    code, _ = new_pairing_code()
    return RedirectResponse(f"/admin?code={code}", status_code=303)


@app.post("/admin/revoke/{pair_id}", dependencies=[Depends(require_local)])
def admin_revoke(pair_id: int):
    revoke(pair_id)
    return RedirectResponse("/admin", status_code=303)
