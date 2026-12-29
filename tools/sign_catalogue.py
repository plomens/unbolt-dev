#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright 2026, Unbolt Inc.

"""Wrap a pack catalogue in the signed envelope Unpaq verifies (audit gap 2).

A per-entry signature protects the pack bytes; it says nothing about the *list*.
A mirror that drops or reorders entries still serves valid-looking rows. The
envelope signs the whole document, and Unpaq verifies it before parsing
(`data/Catalogue.kt`, schema `ubpack-catalogue/1-envelope`).

Payload canonicalisation must match `Catalogue.canonicalJson` byte for byte:
sorted keys, no whitespace, JSON string quoting.

    tools/sign_catalogue.py sign   <catalogue.json> [--out <file>]
    tools/sign_catalogue.py verify <signed.json>
    tools/sign_catalogue.py unwrap <signed.json>
"""
from __future__ import annotations

import argparse
import base64
import json
import os
import sys

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

HOME = os.path.expanduser("~")
KEY_PATH = os.environ.get("UBPACK_KEY", os.path.join(HOME, ".config", "unbolt", "pack-signing.pem"))
KEYS_JSON = os.environ.get("UBPACK_KEYS", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "spec", "pack-keys.json"))
SCHEMA = "ubpack-catalogue/1-envelope"
ALG = "ecdsa-p256-sha256"


def canonical(value) -> str:
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, (int, float)):
        return str(value)
    if isinstance(value, str):
        return json.dumps(value, ensure_ascii=False)
    if isinstance(value, list):
        return "[" + ",".join(canonical(v) for v in value) + "]"
    if isinstance(value, dict):
        return "{" + ",".join(json.dumps(k, ensure_ascii=False) + ":" + canonical(value[k])
                              for k in sorted(value)) + "}"
    raise TypeError(type(value))


def sign(path: str, out: str | None, key_id: str = "unbolt-2026", key_path: str = KEY_PATH) -> None:
    with open(path, encoding="utf-8") as fh:
        doc = json.load(fh)
    payload = canonical(doc).encode("utf-8")
    with open(key_path, "rb") as fh:
        key = serialization.load_pem_private_key(fh.read(), password=None)
    der = key.sign(payload, ec.ECDSA(hashes.SHA256()))
    envelope = {
        "schema": SCHEMA,
        "alg": ALG,
        "keyId": key_id,
        "payload": doc,
        "sig": base64.b64encode(der).decode("ascii"),
    }
    dest = out or path
    with open(dest, "w", encoding="utf-8") as fh:
        json.dump(envelope, fh, indent=2)
        fh.write("\n")
    print("signed %s -> %s (%d entries)" % (path, dest, len(doc.get("packs", []))))


def trusted(key_id: str) -> bytes:
    with open(KEYS_JSON, encoding="utf-8") as fh:
        keys = json.load(fh).get("keys", {})
    entry = keys.get(key_id)
    if entry is None:
        raise SystemExit("unknown key id: %s" % key_id)
    value = entry["key"] if isinstance(entry, dict) else entry
    return base64.b64decode(value)


def verify(path: str) -> tuple[bool, str]:
    with open(path, encoding="utf-8") as fh:
        env = json.load(fh)
    if env.get("schema") != SCHEMA:
        return False, "not an envelope"
    if env.get("alg") != ALG:
        return False, "unsupported alg"
    key_id = env.get("keyId", "")
    payload = env.get("payload")
    if payload is None:
        return False, "no payload"
    data = canonical(payload).encode("utf-8")
    from cryptography.hazmat.primitives.serialization import load_der_public_key
    pub = load_der_public_key(trusted(key_id))
    try:
        pub.verify(base64.b64decode(env.get("sig", "")), data, ec.ECDSA(hashes.SHA256()))
    except Exception:
        return False, "signature does not verify"
    return True, key_id


def main() -> int:
    ap = argparse.ArgumentParser(description="Sign/verify the pack catalogue envelope")
    sub = ap.add_subparsers(dest="cmd", required=True)
    p_sign = sub.add_parser("sign"); p_sign.add_argument("catalogue"); p_sign.add_argument("--out", default=None)
    p_verify = sub.add_parser("verify"); p_verify.add_argument("signed")
    p_unwrap = sub.add_parser("unwrap"); p_unwrap.add_argument("signed")
    args = ap.parse_args()

    if args.cmd == "sign":
        sign(args.catalogue, args.out)
        ok, detail = verify(args.out or args.catalogue)
        print("%s %s" % ("OK" if ok else "FAILED", detail))
        return 0 if ok else 1
    if args.cmd == "verify":
        ok, detail = verify(args.signed)
        print("%s %s" % ("OK" if ok else "BROKEN", detail))
        return 0 if ok else 1
    with open(args.signed, encoding="utf-8") as fh:
        print(json.dumps(json.load(fh)["payload"], indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
