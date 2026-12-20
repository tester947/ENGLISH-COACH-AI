"""Daily AI allowance, enforced on the server (blueprint 2.3 / 15)."""
from __future__ import annotations

from datetime import datetime, timedelta, timezone

from fastapi import HTTPException

from . import db
from .config import settings


def is_premium(user_id: int) -> bool:
    with db.tx() as c:
        row = c.execute("SELECT premium, premium_checked_at FROM users WHERE id = ?", (user_id,)).fetchone()
    if not row or not row["premium"]:
        return False
    try:
        checked = datetime.fromisoformat(row["premium_checked_at"])
    except (TypeError, ValueError):
        return False
    return datetime.now(timezone.utc).replace(tzinfo=None) - checked < timedelta(days=settings.premium_grace_days)


def limit_for(user_id: int) -> int:
    return settings.premium_seconds_per_day if is_premium(user_id) else settings.free_seconds_per_day


def used_today(user_id: int) -> int:
    with db.tx() as c:
        row = c.execute("SELECT ai_seconds_used FROM daily_usage WHERE user_id = ? AND date = ?", (user_id, db.today())).fetchone()
    return int(row["ai_seconds_used"]) if row else 0


def remaining(user_id: int) -> int:
    return max(0, limit_for(user_id) - used_today(user_id))


def ensure_available(user_id: int) -> None:
    if remaining(user_id) <= 0:
        raise HTTPException(429, "Daily AI allowance used up. It resets tomorrow.")


def charge(user_id: int, seconds: float) -> int:
    secs = max(0, int(round(seconds)))
    with db.tx() as c:
        c.execute(
            """INSERT INTO daily_usage(user_id, date, ai_seconds_used, request_count) VALUES (?,?,?,1)
               ON CONFLICT(user_id, date) DO UPDATE SET ai_seconds_used = ai_seconds_used + excluded.ai_seconds_used,
               request_count = request_count + 1""",
            (user_id, db.today(), secs),
        )
    return remaining(user_id)


def summary(user_id: int) -> dict:
    limit = limit_for(user_id)
    used = used_today(user_id)
    return {
        "date": db.today(),
        "seconds_used": used,
        "seconds_limit": limit,
        "seconds_remaining": max(0, limit - used),
        "plan": "premium" if limit == settings.premium_seconds_per_day else "free",
    }
