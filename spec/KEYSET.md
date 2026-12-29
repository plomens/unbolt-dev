# Signed keyset format — `ubpack-keyset/1`

Status: **draft format specification** (2026-12-03). Defines how Unbolt pack signing keys are distributed and updated. Production root keys and signing ceremonies are managed outside this repository; this repository defines the format and contract data.

## Purpose

`spec/pack-keys.json` today is an unsigned JSON file. A signed keyset lets clients and CI verify that a key distribution/update was published by a trusted keyset root, not merely copied into place.

## File format

```json
{
  "schema": "ubpack-keyset/1",
  "id": "unbolt-pack-keys",
  "version": 1,
  "issued": "2026-12-03T00:00:00Z",
  "expires": "2027-12-03T00:00:00Z",
  "keys": {
    "unbolt-2026": "<base64 DER SubjectPublicKeyInfo>"
  },
  "revoked": ["old-key-id"],
  "signature": {
    "alg": "ecdsa-p256-sha256",
    "keyId": "unbolt-keyset-root-2026",
    "sig": "<base64 DER ECDSA signature>"
  }
}
```

Required: `schema`, `id`, `version` (integer >= 1), `keys` (object, keyId → base64 DER SPKI string). `revoked` is optional (array of keyId strings, default empty). `issued`/`expires` are optional ISO-8601 timestamps; verifiers may enforce expiry when present. `signature` is required for a **signed keyset**.

## Signature

Algorithm: `ecdsa-p256-sha256` (ECDSA P-256 over SHA-256, DER-encoded signature), same primitive as `.ubpack` signatures.

Signed bytes are UTF-8 ASCII lines, LF-terminated, deterministic:

```
ubpack-keyset/1
<id>
<version>
<issued-or-empty>
<expires-or-empty>
<keyId> <base64-spki>
...
revoked <keyId>
...
```

Rules:
- `keys` entries are emitted in ascending keyId order, one per line: `<keyId> <base64-spki>`.
- `revoked` entries are emitted in ascending keyId order, one per line: `revoked <keyId>`. If no revoked keys, no revoked lines are emitted.
- `issued`/`expires` are the exact string values from the JSON, or empty string if absent.
- The `signature` field is not included in signed bytes.
- Trailing newline is included.

## Verification policy

- **Signed keyset** (`signature` present): verification MUST fail closed if signature is missing, malformed, algorithm unsupported, keyId unknown to trusted root keys, signature invalid, or signed payload does not match content.
- **Unsigned keyset** (`signature` absent): `verify_keyset.py` reports `unsigned`. Callers that require signed distribution MUST reject it (`--require-signed`).
- Unknown `schema` is rejected.
- `version` must be integer >= 1. For updates, callers should reject versions <= currently pinned version (rollback protection).
- `revoked` keyIds must not appear as active keys.

## Trust roots

Keyset root public keys are pinned out-of-band (repo/config/device trust store). The verifier accepts `--root-keys <file>` with format:

```json
{
  "keys": {
    "unbolt-keyset-root-2026": "<base64 DER SubjectPublicKeyInfo>"
  }
}
```

No private keys in repos, APKs, CI logs, or artifacts.

## Files

- `spec/pack-keys.json` — current unsigned pack key distribution (legacy). Migration to a signed keyset is managed by the maintainers.
- `spec/community-keys.json` — community signer metadata; not a signature root.

## Outside this repository

- Generating production root keys and storing private halves.
- Signing and publishing official keyset updates.
- Device and app trust-store pinning, and key rotation.
- CI secrets for signing, if used.
