"""Device pairing, token auth, local-admin guard and rate limiting (blueprint 3.3, 14.3)."""
from __future__ import annotations

import hashlib
import secrets
import time
from collections import defaultdict, deque
from dataclasses import dataclass

from fastapi import Depends, Header, HTTPException, Request

from . import db
from .config import settings

CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"  # no 0/O/1/I


def hash_token(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


def new_pairing_code() -> tuple[str, int]:
    code = "".join(secrets.choice(CODE_ALPHABET) for _ in range(6))
    expires = time.time() + settings.pairing_code_ttl
    with db.tx() as c:
        c.execute("DELETE FROM pairing_codes WHERE expires_at < ? OR used = 1", (time.time(),))
        c.execute("INSERT INTO pairing_codes(code, expires_at) VALUES (?, ?)", (code, expires))
    return code, settings.pairing_code_ttl


_failed_pairs: deque[float] = deque(maxlen=50)


def confirm_pairing(code: str, device_id: str, device_name: str) -> tuple[str, int]:
    now = time.time()
    # Brute-force protection: max 10 failed attempts per 5 minutes.
    recent = [t for t in _failed_pairs if now - t < 300]
    if len(recent) >= 10:
        raise HTTPException(429, "Too many pairing attempts. Wait a few minutes and create a new code.")
    code = code.strip().upper()
    with db.tx() as c:
        row = c.execute("SELECT * FROM pairing_codes WHERE code = ? AND used = 0 AND expires_at > ?", (code, now)).fetchone()
        if row is None:
            _failed_pairs.append(now)
            raise HTTPException(403, "Invalid or expired pairing code. Create a new code on the PC admin page.")
        c.execute("UPDATE pairing_codes SET used = 1 WHERE code = ?", (code,))
        # Re-pairing the same phone keeps its user (and its usage history).
        existing = c.execute("SELECT user_id FROM device_pairs WHERE device_id = ? ORDER BY id DESC LIMIT 1", (device_id,)).fetchone()
        if existing:
            user_id = existing["user_id"]
            c.execute("UPDATE device_pairs SET revoked_at = CURRENT_TIMESTAMP WHERE device_id = ? AND revoked_at IS NULL", (device_id,))
        else:
            user_id = c.execute("INSERT INTO users(display_name) VALUES (?)", (device_name[:60],)).lastrowid
        token = secrets.token_urlsafe(32)
        c.execute("INSERT INTO device_pairs(user_id, device_id, device_name, token_hash) VALUES (?,?,?,?)",
                  (user_id, device_id[:100], device_name[:100], hash_token(token)))
    return token, user_id


@dataclass
class Device:
    pair_id: int
    user_id: int
    device_name: str


_rate: dict[int, deque] = defaultdict(lambda: deque(maxlen=200))


def require_device(authorization: str = Header(default="")) -> Device:
    if not authorization.lower().startswith("bearer "):
        raise HTTPException(401, "Missing device token. Pair this phone with the PC first.")
    token = authorization[7:].strip()
    with db.tx() as c:
        row = c.execute(
            "SELECT id, user_id, device_name FROM device_pairs WHERE token_hash = ? AND revoked_at IS NULL",
            (hash_token(token),),
        ).fetchone()
        if row is None:
            raise HTTPException(401, "This phone is not paired (or was revoked). Pair again.")
        c.execute("UPDATE device_pairs SET last_seen_at = CURRENT_TIMESTAMP WHERE id = ?", (row["id"],))
    device = Device(row["id"], row["user_id"], row["device_name"] or "")
    # Simple per-user rate limit.
    now = time.time()
    q = _rate[device.user_id]
    while q and now - q[0] > 60:
        q.popleft()
    if len(q) >= settings.requests_per_minute:
        raise HTTPException(429, "Too many requests. Slow down a little.")
    q.append(now)
    return device


def require_local(request: Request) -> None:
    """Admin endpoints are only reachable from the PC itself."""
    host = request.client.host if request.client else ""
    if host not in ("127.0.0.1", "::1", "localhost", "testclient"):
        raise HTTPException(403, "Admin is only available on the PC (open http://127.0.0.1:%d/admin)." % settings.port)


def revoke(pair_id: int) -> None:
    with db.tx() as c:
        c.execute("UPDATE device_pairs SET revoked_at = CURRENT_TIMESTAMP WHERE id = ?", (pair_id,))
