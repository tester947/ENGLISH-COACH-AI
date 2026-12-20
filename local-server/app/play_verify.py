"""Optional server-side verification of Google Play subscription purchase tokens.

Set EC_PLAY_SERVICE_ACCOUNT to a Google Cloud service-account JSON key that has
access to your app in Play Console (Users & permissions → "View financial data").
Needs: pip install google-auth requests. Without it, the server accepts the
phone's entitlement report (fine for a private, owner-run PC) and marks it unverified.
"""
from __future__ import annotations

import logging

from .config import settings

log = logging.getLogger("english_coach.play")
ACTIVE_STATES = {"SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD"}


def verify(purchase_token: str, package_name: str | None = None) -> bool | None:
    """True/False when verified with Google; None when verification is not configured or failed to run."""
    if not settings.play_service_account or not purchase_token:
        return None
    try:
        from google.auth.transport.requests import AuthorizedSession
        from google.oauth2 import service_account

        creds = service_account.Credentials.from_service_account_file(
            settings.play_service_account, scopes=["https://www.googleapis.com/auth/androidpublisher"])
        session = AuthorizedSession(creds)
        pkg = package_name or settings.play_package_name
        url = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{pkg}/purchases/subscriptionsv2/tokens/{purchase_token}"
        resp = session.get(url, timeout=15)
        if resp.status_code != 200:
            log.warning("Play verification HTTP %s", resp.status_code)
            return False if resp.status_code in (400, 404, 410) else None
        return resp.json().get("subscriptionState") in ACTIVE_STATES
    except Exception as exc:
        log.warning("Play verification unavailable: %s", exc)
        return None
