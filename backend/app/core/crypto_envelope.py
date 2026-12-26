"""Public-key hybrid encryption envelope (RSA-OAEP-SHA256 + AES-256-GCM) for offline relay.

Security design:
- The backend holds the ONLY RSA-2048 private key (loaded from env or local gitignored file).
- Android apps ONLY ever receive the SPKI public key via GET /api/relay/public-key.
- Relay phones (Phone B) see only minimal routing metadata (packet_id, hop_count, max_hops,
  ttl_seconds, created_at_ms, expires_at_ms, key_id) and opaque ciphertext.
- Relay phones cannot read rider identity, GPS coordinates, severity, or sensor summaries.
"""
from __future__ import annotations

import base64
import hashlib
import json
import os
from pathlib import Path
from typing import Any, Dict, Tuple

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

SCHEME_NAME = "RSA-OAEP-256+AES-256-GCM"

_BACKEND_DIR = Path(__file__).resolve().parents[2]
_KEYS_DIR = _BACKEND_DIR / ".keys"
_PRIVATE_KEY_PATH = _KEYS_DIR / "relay_private.pem"
_PUBLIC_KEY_PATH = _KEYS_DIR / "relay_public.pem"

_cached_private_key: rsa.RSAPrivateKey | None = None
_cached_public_key: rsa.RSAPublicKey | None = None
_cached_key_id: str | None = None


def _compute_key_id(spki_der: bytes) -> str:
    return "rk-" + hashlib.sha256(spki_der).hexdigest()[:16]


def _load_or_create_keypair() -> Tuple[rsa.RSAPrivateKey, rsa.RSAPublicKey, str]:
    global _cached_private_key, _cached_public_key, _cached_key_id
    if _cached_private_key and _cached_public_key and _cached_key_id:
        return _cached_private_key, _cached_public_key, _cached_key_id

    env_priv_b64 = os.getenv("RELAY_PRIVATE_KEY_PEM_B64")
    if env_priv_b64:
        priv_bytes = base64.b64decode(env_priv_b64.encode("utf-8"))
        priv_key = serialization.load_pem_private_key(priv_bytes, password=None)
        if not isinstance(priv_key, rsa.RSAPrivateKey):
            raise ValueError("RELAY_PRIVATE_KEY_PEM_B64 must contain an RSA private key.")
        pub_key = priv_key.public_key()
    elif _PRIVATE_KEY_PATH.is_file():
        priv_key = serialization.load_pem_private_key(_PRIVATE_KEY_PATH.read_bytes(), password=None)
        if not isinstance(priv_key, rsa.RSAPrivateKey):
            raise ValueError("Stored relay private key must be RSA.")
        pub_key = priv_key.public_key()
    else:
        _KEYS_DIR.mkdir(parents=True, exist_ok=True)
        priv_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        pub_key = priv_key.public_key()
        _PRIVATE_KEY_PATH.write_bytes(
            priv_key.private_bytes(
                encoding=serialization.Encoding.PEM,
                format=serialization.PrivateFormat.PKCS8,
                encryption_algorithm=serialization.NoEncryption(),
            )
        )
        _PUBLIC_KEY_PATH.write_bytes(
            pub_key.public_bytes(
                encoding=serialization.Encoding.PEM,
                format=serialization.PublicFormat.SubjectPublicKeyInfo,
            )
        )

    spki_der = pub_key.public_bytes(
        encoding=serialization.Encoding.DER,
        format=serialization.PublicFormat.SubjectPublicKeyInfo,
    )
    key_id = _compute_key_id(spki_der)

    _cached_private_key = priv_key
    _cached_public_key = pub_key
    _cached_key_id = key_id
    return priv_key, pub_key, key_id


def get_public_key_info() -> Dict[str, Any]:
    _, pub_key, key_id = _load_or_create_keypair()
    pub_pem = pub_key.public_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PublicFormat.SubjectPublicKeyInfo,
    ).decode("utf-8")
    spki_der = pub_key.public_bytes(
        encoding=serialization.Encoding.DER,
        format=serialization.PublicFormat.SubjectPublicKeyInfo,
    )
    return {
        "key_id": key_id,
        "scheme": SCHEME_NAME,
        "public_key_pem": pub_pem,
        "public_key_spki_b64": base64.b64encode(spki_der).decode("ascii"),
        "private_key_stored_on_client": False,
        "note": "Demo RSA-2048 public key. Private key remains exclusively on the backend.",
    }


def encrypt_envelope(plaintext_payload: Dict[str, Any], aad_packet_id: str) -> Dict[str, str]:
    """Encrypt a payload using the backend public key (used by tests/helpers)."""
    _, pub_key, key_id = _load_or_create_keypair()
    aes_key = os.urandom(32)
    iv = os.urandom(12)
    aad = aad_packet_id.encode("utf-8")
    raw = json.dumps(plaintext_payload, sort_keys=True, separators=(",", ":"), default=str).encode("utf-8")

    aesgcm = AESGCM(aes_key)
    ct = aesgcm.encrypt(iv, raw, aad)

    enc_key = pub_key.encrypt(
        aes_key,
        padding.OAEP(
            mgf=padding.MGF1(algorithm=hashes.SHA256()),
            algorithm=hashes.SHA256(),
            label=None,
        ),
    )
    return {
        "key_id": key_id,
        "scheme": SCHEME_NAME,
        "encrypted_key_b64": base64.b64encode(enc_key).decode("ascii"),
        "iv_b64": base64.b64encode(iv).decode("ascii"),
        "ciphertext_b64": base64.b64encode(ct).decode("ascii"),
    }


def decrypt_envelope(
    key_id: str,
    encrypted_key_b64: str,
    iv_b64: str,
    ciphertext_b64: str,
    aad_packet_id: str,
) -> Dict[str, Any]:
    """Decrypt and authenticate an envelope produced by Android EnvelopeCrypto."""
    priv_key, _, active_key_id = _load_or_create_keypair()
    if key_id != active_key_id:
        raise KeyError(f"Key ID mismatch: envelope uses '{key_id}', server holds '{active_key_id}'.")

    enc_key = base64.b64decode(encrypted_key_b64.encode("ascii"))
    iv = base64.b64decode(iv_b64.encode("ascii"))
    ct = base64.b64decode(ciphertext_b64.encode("ascii"))

    if len(iv) != 12:
        raise ValueError("AES-GCM IV must be exactly 12 bytes.")

    aes_key = priv_key.decrypt(
        enc_key,
        padding.OAEP(
            mgf=padding.MGF1(algorithm=hashes.SHA256()),
            algorithm=hashes.SHA256(),
            label=None,
        ),
    )
    if len(aes_key) != 32:
        raise ValueError("Decrypted AES key must be 32 bytes (AES-256).")

    aesgcm = AESGCM(aes_key)
    raw = aesgcm.decrypt(iv, ct, aad_packet_id.encode("utf-8"))
    return json.loads(raw.decode("utf-8"))
