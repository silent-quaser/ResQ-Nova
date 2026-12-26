# Cryptographic Key Setup & Management Guide

This document explains how ResQ-Nova secures offline peer-to-peer emergency relay envelopes without ever embedding private keys or backend signing secrets in the Android APK.

## 1. Architecture Summary

- **Scheme:** `RSA-OAEP-256 + AES-256-GCM` hybrid envelope encryption.
- **Public Key (Client — Safe to Distribute):** Stored in `android/app/src/main/assets/relay_public_key.json` (and dynamically refreshed from `GET /api/relay/public-key` when online).
- **Private Key (Server — Strictly Secret):** Kept **only** on the FastAPI backend via either:
  1. Environment variable `RELAY_PRIVATE_KEY_PEM_B64` (recommended for staging/cloud deployments), **or**
  2. Local gitignored file `backend/.keys/relay_private.pem` (auto-generated on first local run).
- **Audit Guarantee:** No private key (`.pem`/`.key`), `ALERT_SIGNING_SECRET`, or `JWT_SECRET_KEY` is included in this archive or inside `apk/app-debug.apk`.

---

## 2. Generating a Fresh Backend RSA-2048 Keypair (Auditor Setup)

From the project root (`ResQ-Nova/`), run:

```powershell
# Windows PowerShell
python scripts/export_relay_public_key.py
```

```sh
# Linux / macOS
python3 scripts/export_relay_public_key.py
```

This does two things:
1. Generates a fresh RSA-2048 keypair under `backend/.keys/` (`relay_private.pem` and `relay_public.pem`, both gitignored).
2. Exports **only the public key** (`key_id`, `scheme`, `public_key_pem`, `public_key_spki_b64`) to `android/app/src/main/assets/relay_public_key.json`.

> **Important:** Because private keys are intentionally excluded from this audit archive, running the backend on a new machine will generate a new keypair with a different `key_id`. On any Android phone pointing at that backend, open **Settings → Test & Fetch Key** once while online so the phone caches the matching server public key. Otherwise, uploading an envelope encrypted with the old key returns **HTTP 409 (`Key ID mismatch`)**.

---

## 3. Supplying the Private Key via Environment Variable (Recommended for Hosting)

To avoid writing a private key file on disk in hosted environments:

```sh
# Generate an RSA-2048 PKCS#8 private key in memory/file
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out relay_private.pem

# Base64-encode it into RELAY_PRIVATE_KEY_PEM_B64 (single line)
# Linux / macOS:
export RELAY_PRIVATE_KEY_PEM_B64="$(base64 -w 0 relay_private.pem)"

# Windows PowerShell:
$env:RELAY_PRIVATE_KEY_PEM_B64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes("relay_private.pem"))

# Delete the temporary file if desired once stored in your secret manager
```

Also set fresh non-default values for `JWT_SECRET_KEY`, `ALERT_SIGNING_SECRET`, and `ENCRYPTION_KEY_B64` before any non-local deployment. See `.env.example` for all configuration variables.
