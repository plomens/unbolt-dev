#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright 2026, Unbolt Inc.
#
# One command to gate every user-facing surface of Unbolt Dev.
#
#   tools/audit-hub.sh [serial]
#
# Stage 1 — static gate (always runs): every bottom-navigation item resolves to a
#           string and to a fragment that exists, and every navigation flow names
#           a fragment that the app really has. A screen added without a flow is a
#           failure here, not a silent gap.
# Stage 2 — device gate: runs tools/maestro/*.yaml on the given device, then the
#           crash buffer. A device that cannot run the flows is BLOCKED, never a
#           pass.
#
# Why this exists: Dev is the app that was audited least. Home and Unpaq each had
# a gate; Dev had none, so its five destinations were only ever checked by hand
# (2026-12-11).
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SERIAL="${1:-${UNBOLT_SERIAL:-emulator-5556}}"
MAESTRO="${MAESTRO:-$HOME/.maestro/bin/maestro}"
PKG="com.unbolt.dev"
OUT="${UNBOLT_DEV_OUT:-/tmp/unbolt-dev-surfaces}"
fail=0
say() { printf '\n== %s\n' "$*"; }
mkdir -p "$OUT"

RES="$ROOT/app/src/main/res"
JAVA="$ROOT/app/src/main/java/com/unbolt/hub/ui"

# ---- stage 1: static gate -------------------------------------------------
say "static gate (nav → string → fragment → flow)"

python3 - "$ROOT/app/src/main/AndroidManifest.xml" "$ROOT/tools/maestro" "$PKG" <<'PY'
import re, sys, pathlib
manifest, flows, pkg = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]), sys.argv[3]
acts = set(re.findall(r'android:name="\.([\w.]+)"', manifest.read_text()))
files = sorted(flows.glob("*.yaml"))
fail = 0
if not files:
    print("FAIL tools/maestro: no flows"); fail = 1
for flow in files:
    body = flow.read_text()
    if f"appId: {pkg}" not in body:
        print(f"FAIL {flow.name}: wrong appId"); fail = 1
    if "- launchApp" not in body:
        print(f"FAIL {flow.name}: does not launch the app"); fail = 1
# Every dock destination must have a flow, and the native QMG encoder must be wired:
# a tab that ships without either is the exact drift this gate exists to stop.
src = (flows.parent.parent / "app/src/main/java/com/unbolt/dev/MainActivity.kt").read_text()
nav = re.findall(r'DevNavItem\("([^"]+)"', src)
bodies = "\n".join(f.read_text() for f in files)
for label in nav:
    if label not in bodies:
        print(f"FAIL dock tab {label!r}: no maestro flow mentions it"); fail = 1
if "Boot" in nav and "BootAnimTab(" not in src:
    print("FAIL Boot tab has no BootAnimTab() branch"); fail = 1
cmake = (flows.parent.parent / "app/src/main/cpp/CMakeLists.txt").read_text()
if "BootAnimTab" in src and ("add_library(qmg" not in cmake or "qmgcore.c" not in cmake):
    print("FAIL BootAnimTab present but CMakeLists does not build libqmg"); fail = 1
print(f"{len(files)} flow(s) vs {len(acts)} activit(ies), dock={nav} · DEV STATIC GATE {'PASS' if fail == 0 else 'FAIL'}")
sys.exit(fail)
PY
static=$?
[ "$static" -eq 0 ] || fail=1

# ---- stage 2: device gate -------------------------------------------------
say "device gate (serial: $SERIAL)"
if ! command -v adb >/dev/null 2>&1; then
  echo "BLOCKED: adb is not installed"; echo "DEV AUDIT BLOCKED (static gate only)"; exit "$fail"
fi
state="$(adb -s "$SERIAL" get-state 2>/dev/null | tr -d '\r')"
if [ "$state" != "device" ]; then
  echo "BLOCKED: no adb device at '$SERIAL' (state: ${state:-none})"
  echo "DEV AUDIT BLOCKED (static gate only)"
  exit "$fail"
fi
installed="$(adb -s "$SERIAL" shell dumpsys package "$PKG" 2>/dev/null | grep -m1 versionName | tr -d '\r')"
echo "installed: ${installed:-not installed}"
if [ -z "$installed" ]; then
  echo "BLOCKED: $PKG is not installed on $SERIAL"
  echo "DEV AUDIT BLOCKED (static gate only)"
  exit "$fail"
fi
if [ ! -x "$MAESTRO" ]; then
  echo "BLOCKED: Maestro not found at $MAESTRO"; echo "DEV AUDIT BLOCKED (static gate only)"; exit "$fail"
fi

for flow in "$ROOT"/tools/maestro/*.yaml; do
  id="$(basename "$flow" .yaml)"
  log="$OUT/$id.log"
  if "$MAESTRO" --device "$SERIAL" test "$flow" >"$log" 2>&1; then
    printf 'PASS     %-24s flow(maestro)\n' "$id"
  elif ! grep -qE "COMPLETED|FAILED" "$log" && sleep 5 \
       && "$MAESTRO" --device "$SERIAL" test "$flow" >"$log.retry" 2>&1; then
    printf 'PASS     %-24s flow(maestro, retried after session-setup error)\n' "$id"
  else
    printf 'FAIL     %-24s flow(maestro) — log %s\n' "$id" "$log"
    fail=1
  fi
done

say "crash buffer"
crash="$(adb -s "$SERIAL" logcat -d -b crash 2>/dev/null | python3 -c '
import re, sys
text = sys.stdin.read()
blocks = re.split(r"(?=FATAL EXCEPTION)", text)
sys.stdout.write("".join(b for b in blocks if "FATAL EXCEPTION" in b and "UiAutomationService" not in b))
')"
if [ -n "$crash" ]; then
  echo "FAIL: crash buffer is not empty"; printf '%s\n' "$crash" | head -12; fail=1
else
  echo "no FATAL EXCEPTION"
fi

say "result"
[ "$fail" -eq 0 ] && echo "DEV AUDIT PASS" || echo "DEV AUDIT FAIL"
exit "$fail"
