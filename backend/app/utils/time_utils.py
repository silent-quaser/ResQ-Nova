"""UTC timestamp normalization utilities for SQLite/FastAPI timezone consistency."""
from __future__ import annotations

from datetime import datetime, timezone
from typing import Optional


def ensure_utc(dt: Optional[datetime]) -> Optional[datetime]:
    """Attach UTC tzinfo when SQLite returns a naive datetime."""
    if dt is None:
        return None
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def to_utc_iso(dt: Optional[datetime]) -> Optional[str]:
    """Return a timezone-aware ISO 8601 UTC timestamp string (e.g. 2026-12-26T08:32:14+00:00)."""
    utc_dt = ensure_utc(dt)
    return utc_dt.isoformat() if utc_dt is not None else None
