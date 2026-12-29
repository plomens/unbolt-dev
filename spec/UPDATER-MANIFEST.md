# Updater manifest schema (desktop)

Status: **specification** (2026-12-03). Defines optional signature fields and fail-closed
verification behavior for the desktop update manifest. No real signing keys are shipped or
committed.

## Schema

The desktop update manifest uses `schema: 3` (`versions.json`).

### Required integrity fields

Per tool entry (`tools.<name>`):
- `version` (string)
- artifact URLs: `apk`, `deb`, `exe` (string, site-relative `/downloads/...`)
- artifact sizes: `apkSize`, `debSize`, `exeSize` (integer bytes)
- artifact hashes: `apkSha256`, `debSha256`, `exeSha256` (lowercase hex SHA-256 of artifact bytes)

Updaters must enforce the URL allowlist and SHA-256 before installing.

### Optional signature fields (fail closed when present)

Manifest-level (top-level):
- `manifestSignature` — signature over the canonical manifest payload
- `manifestSigKeyId` — trusted key id
- `manifestSignatureAlg` — optional; e.g. `ed25519`, `minisign`

Aliases accepted for compatibility: `signature`, `sigKeyId`, `sig_key_id`, `signatureAlg`.

Per-artifact (tool entry):
- `debSignature`, `debSigKeyId`, `debSignatureAlg`
- `exeSignature`, `exeSigKeyId`, `exeSignatureAlg`
- `apkSignature`, `apkSigKeyId`, `apkSignatureAlg`

Producers should use the canonical camelCase fields above.

## Examples

- `spec/examples/update-manifest/versions.unsigned.example.json` — unsigned, SHA-256 only.
- `spec/examples/update-manifest/versions.signed.example.json` — shows signature field placement
  with placeholder values (no real keys, certificates or signatures).

## Verification flow (fail closed)

1. **Fetch manifest** over HTTPS from the trusted origin; reject non-allowlisted URLs.
2. **Parse schema**: require `schema == 3`; validate expected types.
3. **Check signature fields**:
   - If no signature fields are present: continue with the SHA-256-only flow.
   - If any signature or `sig_key_id` field is present: signature and key id must be complete,
     and verification must succeed against configured trusted keys. Missing trusted key
     configuration fails closed (the update is blocked with a clear error).
4. **Select artifact** for platform/arch; enforce the URL allowlist.
5. **Download artifact** to a temp file; verify size and SHA-256.
6. **Verify artifact signature** if present (after hash, before install/replace) using the
   trusted key for `*SigKeyId`.
7. **Install/replace** only after all checks pass.
8. **Report**: never claim "signed" or "verified" unless signature verification passed with a
   trusted key.

## Generator and release gate behavior

The website manifest generator carries optional artifact signature fields from its version
metadata into `versions.json`:
- per artifact: `signature`, `sigKeyId`/`sig_key_id` -> emits `*Signature`, `*SigKeyId`
- manifest-level: `manifestSignature`, `manifestSigKeyId`, `signature`, `sigKeyId`, `sig_key_id`

It does **not** generate signatures; those are produced out of band.

Release gate checks validate manifest signature field shape when manifests are checked:
- signature and key id must appear together
- algorithm and name fields must be strings when present
- a manifest with signature fields but no trusted key configuration fails closed in runtime
  updaters; release gates may warn or fail depending on their policy flag

## Outside this repository

- Real key generation, custody, distribution, rotation and revocation.
- Real ed25519/minisign verification in shipped updater builds.
- CI manifest and artifact signing and publication.
- Trust pinning and incident response.
