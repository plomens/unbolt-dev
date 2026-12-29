#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright 2026, Unbolt Inc.

"""Build, sign and verify `ubpack/1` design packs — the one tool for the dev flow.

The format is the one Unpaq validates (`data/PackArchive.kt`) and the one shipped
packs in `$HOME/.local/share/unbolt/design-packs` already use:

    <id>.ubpack (zip)
      manifest.json      schema "ubpack/1", id, version, license, mode, hosts, objects, assets
      tokens.json        colour/radius tokens (see TOKEN_KEYS below)
      objects/<id>.json  one file per object named in the manifest
      assets/...         declared files, hash-checked
      preview.png        optional card image
      signature.json     {alg, keyId, files{name:sha256}, sig} — always the last entry

Signature payload, byte for byte (this is what both validators hash):

    ubpack-signature/1\\n
    <keyId>\\n
    <sha256>  <entry name>\\n      (entries sorted by name, signature.json excluded)

Usage:
    tools/ubpack.py new  <out.ubpack> --name "Cobalt Deck" --id com.unbolt.pack.cobalt-deck
    tools/ubpack.py sign <pack.ubpack>                 # (re)sign in place
    tools/ubpack.py verify <pack.ubpack> [more.ubpack ...]
    tools/ubpack.py selftest                           # build -> verify -> tamper -> reject

Keys: private `~/.config/unbolt/pack-signing.pem` (PKCS#8 EC P-256), public half in
Unpaq's `assets/pack-keys.json` under the id given by `--key-id` (default unbolt-2026).
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import io
import json
import os
import sys
import zipfile

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.asymmetric.utils import decode_dss_signature

SCHEMA = "ubpack/1"
PAYLOAD_HEADER = "ubpack-signature/1"
SIGNATURE_ENTRY = "signature.json"
SIGNATURE_ALG = "ecdsa-p256-sha256"
ZIP_DATE = (1980, 1, 1, 0, 0, 0)

HOME = os.path.expanduser("~")
KEY_PATH = os.environ.get("UBPACK_KEY", os.path.join(HOME, ".config", "unbolt", "pack-signing.pem"))
KEYS_JSON = os.environ.get(
    "UBPACK_KEYS",
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "spec", "pack-keys.json"),
)

# Exactly Unpaq's list (data/PackArchive.kt TOKEN_KEYS) — the validator rejects any
# other key, so this table is the contract, not a preference.
TOKEN_KEYS = {
    "bg", "bg_alt", "surface", "surface_alt", "surface_high", "line", "text", "dim",
    "muted", "primary", "on_primary", "secondary", "tertiary",
    "accent_1", "accent_2", "accent_3", "accent_4", "accent_5", "accent_6",
    "radius", "spring_stiffness", "spring_damping", "duration_ms",
}
COLOUR_KEYS = {
    "bg", "bg_alt", "surface", "surface_alt", "surface_high", "line", "text", "dim",
    "muted", "primary", "on_primary", "secondary", "tertiary",
    "accent_1", "accent_2", "accent_3", "accent_4", "accent_5", "accent_6",
}
NUMERIC_KEYS = {"radius", "spring_stiffness", "spring_damping", "duration_ms"}


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def load_private_key(path: str = KEY_PATH):
    with open(path, "rb") as fh:
        return serialization.load_pem_private_key(fh.read(), password=None)


def load_public_keys(path: str = KEYS_JSON) -> dict[str, str]:
    with open(path, encoding="utf-8") as fh:
        raw = json.load(fh)
    out = {}
    for key_id, value in (raw.get("keys") or {}).items():
        out[key_id] = value["key"] if isinstance(value, dict) else value
    return out


def payload_bytes(digests: dict[str, str], key_id: str) -> bytes:
    lines = [PAYLOAD_HEADER, key_id]
    for name in sorted(digests):
        lines.append("%s  %s" % (digests[name], name))
    return ("\n".join(lines) + "\n").encode("utf-8")


def read_entries(path: str) -> dict[str, bytes]:
    entries: dict[str, bytes] = {}
    with zipfile.ZipFile(path) as zf:
        for info in zf.infolist():
            if info.is_dir():
                continue
            entries[info.filename] = zf.read(info.filename)
    return entries


def write_zip(path: str, entries: dict[str, bytes]) -> None:
    """Stable zip: fixed timestamps, manifest first, signature last."""
    order = sorted(entries, key=lambda n: (n == SIGNATURE_ENTRY, n))
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as zf:
        for name in order:
            info = zipfile.ZipInfo(name, date_time=ZIP_DATE)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, entries[name])
    with open(path, "wb") as fh:
        fh.write(buf.getvalue())


def sign(path: str, key_id: str = "unbolt-2026", key_path: str = KEY_PATH) -> dict[str, str]:
    entries = read_entries(path)
    entries.pop(SIGNATURE_ENTRY, None)
    digests = {name: sha256_hex(data) for name, data in entries.items()}
    payload = payload_bytes(digests, key_id)
    der = load_private_key(key_path).sign(payload, ec.ECDSA(hashes.SHA256()))
    r, s = decode_dss_signature(der)
    # JOSE-style fixed-size r||s would be wrong here: the Kotlin verifier passes the
    # bytes straight to SHA256withECDSA, which wants DER. Keep the DER blob.
    signature = base64.b64encode(der).decode("ascii")
    entries[SIGNATURE_ENTRY] = json.dumps(
        {"alg": SIGNATURE_ALG, "keyId": key_id, "files": digests, "sig": signature},
        indent=2,
    ).encode("utf-8")
    write_zip(path, entries)
    return {"keyId": key_id, "files": len(digests)}


def verify(path: str, public_keys: dict[str, str] | None = None) -> tuple[bool, str]:
    public_keys = public_keys or load_public_keys()
    entries = read_entries(path)
    if SIGNATURE_ENTRY not in entries:
        return False, "no signature"
    sig_doc = json.loads(entries.pop(SIGNATURE_ENTRY))
    if sig_doc.get("alg") != SIGNATURE_ALG:
        return False, "unsupported alg: %s" % sig_doc.get("alg")
    key_id = sig_doc.get("keyId") or ""
    digests = {name: sha256_hex(data) for name, data in entries.items()}
    declared = sig_doc.get("files") or {}
    if set(declared) != set(digests):
        return False, "entry list changed after signing"
    for name, digest in digests.items():
        if declared.get(name) != digest:
            return False, "entry changed after signing: %s" % name
    b64 = public_keys.get(key_id)
    if not b64:
        return False, "unknown signing key: %s" % key_id
    from cryptography.hazmat.primitives.serialization import load_der_public_key
    pub = load_der_public_key(base64.b64decode(b64))
    try:
        pub.verify(base64.b64decode(sig_doc.get("sig", "")),
                   payload_bytes(digests, key_id), ec.ECDSA(hashes.SHA256()))
    except Exception:
        return False, "signature does not verify"
    return True, key_id


DEFAULT_TOKENS = {
    "bg": "#0B1020", "bg_alt": "#0E1428", "surface": "#141A2E", "surface_alt": "#171E36",
    "surface_high": "#1B2340", "line": "#2A3559", "text": "#E8ECFF", "dim": "#9AA6CC",
    "muted": "#6B769B", "primary": "#4F7DFF", "on_primary": "#08101F",
    "secondary": "#B183FF", "tertiary": "#22D3EE",
    "accent_1": "#4F7DFF", "accent_2": "#B183FF", "accent_3": "#22D3EE",
    "accent_4": "#4ADE80", "accent_5": "#FFC46B", "accent_6": "#FF6A3D",
    "radius": "18", "spring_stiffness": "500", "spring_damping": "0.82", "duration_ms": "240",
}

DEFAULT_OBJECT = {
    "polyqon.app.card": {"radius": 18, "border": "@primary", "borderAlpha": 0.32, "padding": 20},
    "hub.tool_card": {"radius": 20, "border": "@accent", "borderAlpha": 0.28, "padding": 16},
    "manager.screen_card": {"radius": 18, "border": "@secondary", "borderAlpha": 0.30, "padding": 16},
    "home.dock": {"radius": 20, "fill": "@surface2", "labelSize": 11},
}


def new_pack(out: str, name: str, pack_id: str, version: str = "1.0.0",
             hosts: list[str] | None = None, tokens: dict | None = None,
             objects: dict | None = None, author: str = "Unbolt Inc.",
             description: str = "", key_id: str = "unbolt-2026",
             min_unpaq: str = "0.1.0") -> None:
    hosts = hosts or ["polyqon-app", "polyqon-module", "unbolt-hub", "unbolt-manager", "unbolt-home"]
    tokens = dict(DEFAULT_TOKENS, **(tokens or {}))
    unknown = set(tokens) - TOKEN_KEYS
    if unknown:
        raise SystemExit("unknown token key(s): %s" % ", ".join(sorted(unknown)))
    objects = objects or DEFAULT_OBJECT
    manifest = {
        "schema": SCHEMA,
        "id": pack_id,
        "name": name,
        "version": version,
        "author": author,
        "description": description or "%s — built by tools/ubpack.py." % name,
        "license": "GPL-3.0-or-later",
        "mode": "dark",
        # Tool-side floor (audit gap 4): an older Unpaq says "needs Unpaq x.y.z"
        # instead of failing cryptically on a field it does not understand.
        "tool": {"minUnpaq": min_unpaq},
        "hosts": [{"id": h} for h in hosts],
        "objects": sorted(objects),
        "assets": {"files": []},
        "tags": ["unbolt", "design"],
    }
    entries: dict[str, bytes] = {
        "manifest.json": json.dumps(manifest, indent=2).encode("utf-8"),
        "tokens.json": json.dumps(tokens, indent=2).encode("utf-8"),
    }
    for obj_id, body in objects.items():
        entries["objects/%s.json" % obj_id] = json.dumps(body, indent=2).encode("utf-8")
    write_zip(out, entries)
    sign(out, key_id=key_id)


def from_json(src: str, out: str, key_id: str = "unbolt-2026") -> None:
    """Turn a Dev workspace export (`unbolt.ubpack.v2` JSON) into a real ubpack/1.

    Dev's own export is a flat JSON document of the workspace; this maps it onto the
    signed format Unpaq accepts, so the two ends finally speak the same language.
    """
    with open(src, encoding="utf-8") as fh:
        doc = json.load(fh)
    props = doc.get("props") or {}
    tokens = dict(DEFAULT_TOKENS)
    corner = props.get("corner")
    if corner is not None:
        tokens["radius"] = str(int(float(corner)))
    palette = str(doc.get("palette") or "").strip().lower()
    tags = [t for t in [palette, "unbolt", "design"] if t]
    object_id = str(doc.get("objectId") or "polyqon.app.card").strip()
    if object_id not in DEFAULT_OBJECT:
        object_id = "polyqon.app.card"
    body = {
        "object": object_id,
        "props": {k: props[k] for k in sorted(props)},
        "source": {"schema": doc.get("schema", ""), "hostLayer": doc.get("hostLayer", "")},
    }
    manifest = {
        "schema": SCHEMA,
        "id": "com.unbolt.pack." + (palette or "workspace").replace(" ", "-"),
        "name": (palette or "Workspace").title() + " Workspace",
        "version": "1.0.0",
        "author": "Unbolt Dev",
        "description": "Built from a Unbolt Dev workspace (%s)." % (palette or "workspace"),
        "license": "GPL-3.0-or-later",
        "mode": "dark",
        # Tool-side floor (audit gap 4): an older Unpaq says "needs Unpaq x.y.z"
        # instead of failing cryptically on a field it does not understand.
        "tool": {"minUnpaq": min_unpaq},
        "hosts": [{"id": h} for h in
                  ["polyqon-app", "polyqon-module", "unbolt-hub", "unbolt-manager", "unbolt-home"]],
        "objects": [object_id],
        "assets": {"files": []},
        "tags": tags,
        "tool": {"minUnpaq": min_unpaq},
    }
    entries: dict[str, bytes] = {
        "manifest.json": json.dumps(manifest, indent=2).encode("utf-8"),
        "tokens.json": json.dumps(tokens, indent=2).encode("utf-8"),
        "objects/%s.json" % object_id: json.dumps(body, indent=2).encode("utf-8"),
    }
    write_zip(out, entries)
    sign(out, key_id=key_id)


def selftest(tmpdir: str) -> int:
    failures = 0

    def check(label: str, ok: bool, detail: str = "") -> None:
        nonlocal failures
        print("%-34s %s%s" % (label, "PASS" if ok else "FAIL", ("  " + detail) if detail and not ok else ""))
        if not ok:
            failures += 1

    path = os.path.join(tmpdir, "selftest.ubpack")
    new_pack(path, "Selftest Pack", "com.unbolt.pack.selftest", description="selftest")
    ok, detail = verify(path)
    check("build + verify", ok, detail)

    entries = read_entries(path)
    check("manifest schema", json.loads(entries["manifest.json"])["schema"] == SCHEMA)
    check("signature is last entry", list(zipfile.ZipFile(path).namelist())[-1] == SIGNATURE_ENTRY)

    # Tamper: change a token after signing -> verify must reject.
    bad = os.path.join(tmpdir, "tampered.ubpack")
    tampered = dict(entries)
    tokens = json.loads(tampered["tokens.json"])
    tokens["primary"] = "#FF0000"
    tampered["tokens.json"] = json.dumps(tokens, indent=2).encode("utf-8")
    write_zip(bad, tampered)
    ok, detail = verify(bad)
    check("tampered pack rejected", not ok, detail)

    # Wrong key id: signature must not verify under another id.
    other = os.path.join(tmpdir, "otherkey.ubpack")
    new_pack(other, "Other Key", "com.unbolt.pack.otherkey", key_id="unbolt-2026")
    keys = load_public_keys()
    ok, _ = verify(other, {"not-the-key": keys["unbolt-2026"]})
    check("unknown key id rejected", not ok)

    print("\nselftest: %s" % ("PASS" if failures == 0 else "%d FAIL" % failures))
    return 0 if failures == 0 else 1


def main() -> int:
    ap = argparse.ArgumentParser(description="Build/sign/verify ubpack/1 design packs")
    sub = ap.add_subparsers(dest="cmd", required=True)

    p_new = sub.add_parser("new", help="write a new signed pack")
    p_new.add_argument("out")
    p_new.add_argument("--name", required=True)
    p_new.add_argument("--id", required=True, dest="pack_id")
    p_new.add_argument("--version", default="1.0.0")
    p_new.add_argument("--key-id", default="unbolt-2026")

    p_sign = sub.add_parser("sign", help="(re)sign a pack in place")
    p_sign.add_argument("pack")
    p_sign.add_argument("--key-id", default="unbolt-2026")

    p_from = sub.add_parser("from-json", help="convert a Dev workspace export into a signed pack")
    p_from.add_argument("src")
    p_from.add_argument("out")
    p_from.add_argument("--key-id", default="unbolt-2026")

    p_verify = sub.add_parser("verify", help="verify one or more packs")
    p_verify.add_argument("packs", nargs="+")

    sub.add_parser("selftest", help="prove build -> verify -> tamper -> reject")

    args = ap.parse_args()
    if args.cmd == "new":
        new_pack(args.out, args.name, args.pack_id, version=args.version, key_id=args.key_id)
        ok, detail = verify(args.out)
        print("%s  %s" % ("signed" if ok else "FAILED", detail))
        return 0 if ok else 1
    if args.cmd == "from-json":
        from_json(args.src, args.out, key_id=args.key_id)
        ok, detail = verify(args.out)
        print("%s  %s" % ("signed" if ok else "FAILED", detail))
        return 0 if ok else 1
    if args.cmd == "sign":
        meta = sign(args.pack, key_id=args.key_id)
        ok, detail = verify(args.pack)
        print("%s (%d files, key %s)" % ("signed" if ok else "FAILED", meta["files"], detail))
        return 0 if ok else 1
    if args.cmd == "verify":
        bad = 0
        for pack in args.packs:
            ok, detail = verify(pack)
            print("%-52s %s  %s" % (os.path.basename(pack), "OK" if ok else "BAD", detail))
            bad += 0 if ok else 1
        return 0 if bad == 0 else 1
    import tempfile
    with tempfile.TemporaryDirectory() as tmp:
        return selftest(tmp)


if __name__ == "__main__":
    raise SystemExit(main())
