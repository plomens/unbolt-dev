#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright 2026, Unbolt Inc.

# One command for the Dev -> Unpaq pack flow.
#
#   tools/pack.sh --name "Signal Halo" --id com.unbolt.pack.signal-halo [--version 1.0.0]
#   tools/pack.sh --from workspace.json --id ... --name ...
#   tools/pack.sh --verify desk.ubpack
#
# What it does, in order:
#   1. builds and signs a real `ubpack/1` archive (tools/ubpack.py);
#   2. verifies the signature against Unpaq's bundled trust store;
#   3. copies it into Vol.5 (`$HOME/.local/share/unbolt/design-packs`);
#   4. with `--push`, pushes it to the attached phone's Download folder and
#      opens Unpaq on it (`am start -a VIEW`), so import is one tap away.
#
# It never edits a host app and never touches a signed pack in place.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VOL5="${VOL5:-$HOME/.local/share/unbolt/design-packs}"
PY="$ROOT/tools/ubpack.py"
SERIAL="${ANDROID_SERIAL:-${1:-}}"

say() { printf '\n== %s\n' "$*"; }

command -v python3 >/dev/null || { echo "python3 is required" >&2; exit 1; }

case "${1:-}" in
  -h|--help) sed -n '2,20p' "${BASH_SOURCE[0]}"; exit 0 ;;
esac

out=""
name=""
pack_id=""
version="1.0.0"
push=0
verify_only=0
from=""
while [ $# -gt 0 ]; do
  case "$1" in
    --name) name="$2"; shift 2 ;;
    --id) pack_id="$2"; shift 2 ;;
    --version) version="$2"; shift 2 ;;
    --from) from="$2"; shift 2 ;;
    --out) out="$2"; shift 2 ;;
    --push) push=1; shift ;;
    --verify) verify_only=1; out="$2"; shift 2 ;;
    --serial) SERIAL="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done

if [ "$verify_only" = "1" ]; then
  say "verify $out"
  python3 "$PY" verify "$out"
  exit $?
fi

[ -n "$name" ] || { echo "--name is required" >&2; exit 2; }
[ -n "$pack_id" ] || { echo "--id is required" >&2; exit 2; }
[ -z "$from" ] || [ -f "$from" ] || { echo "--from file not found: $from" >&2; exit 2; }

out="${out:-$ROOT/build/packs/${pack_id##*.}-$version.ubpack}"
mkdir -p "$(dirname "$out")"

say "build + sign"
if [ -n "$from" ]; then
  python3 "$PY" from-json "$from" "$out" --key-id "${UBPACK_KEY_ID:-unbolt-2026}"
else
  python3 "$PY" new "$out" --name "$name" --id "$pack_id" --version "$version" \
    --key-id "${UBPACK_KEY_ID:-unbolt-2026}"
fi

say "verify against Unpaq's trust store"
python3 "$PY" verify "$out"

say "stage into Vol.5"
mkdir -p "$VOL5"
cp -f "$out" "$VOL5/"
echo "staged $(basename "$out")"

if [ "$push" = "1" ]; then
  command -v adb >/dev/null || { echo "adb not found" >&2; exit 1; }
  adb_args=()
  [ -n "$SERIAL" ] && adb_args=(-s "$SERIAL")
  say "push to the phone"
  adb "${adb_args[@]}" push "$out" /sdcard/Download/
  echo "pushed to /sdcard/Download/$(basename "$out")"
  say "open Unpaq on the file"
  adb "${adb_args[@]}" shell am start -a android.intent.action.VIEW \
    -d "content://com.android.externalstorage.documents/document/primary%3ADownload%2F$(basename "$out")" \
    -t application/zip --grant-read-uri-permission >/dev/null 2>&1 \
    && echo "Unpaq opened" || echo "open failed — import from Unpaq → Import .ubpack"
fi

say "done"
echo "$out"
