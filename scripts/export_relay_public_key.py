"""Generate/export ONLY the demo backend RSA-2048 public key into Android assets.

Never copies private keys or signing secrets into the Android application.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "backend"))

from app.core.crypto_envelope import get_public_key_info


def main() -> None:
    info = get_public_key_info()
    assets_dir = ROOT / "android" / "app" / "src" / "main" / "assets"
    assets_dir.mkdir(parents=True, exist_ok=True)
    out = assets_dir / "relay_public_key.json"
    out.write_text(json.dumps(info, indent=2), encoding="utf-8")
    print(f"Exported public key ONLY (key_id={info['key_id']}) to {out}")


if __name__ == "__main__":
    main()
