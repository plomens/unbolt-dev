#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Generate SuiteContract constants from spec/suite-link.json.

Usage: python3 tools/gen_suite_link.py [--check]
  --check  fail if generated files differ from on-disk files
"""
from __future__ import annotations
import json, os, sys, pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
SPEC = ROOT / "spec" / "suite-link.json"

TARGETS = [
    # (path relative to workspace root, package, language)
    ("unbolt-dev/app/src/main/java/com/unbolt/dev/SuiteContract.kt", "com.unbolt.dev", "kt"),
    ("unpaq/app/src/main/java/com/unbolt/unpaq/SuiteContract.kt", "com.unbolt.unpaq", "kt"),
    ("UnboltHub/app/src/main/java/com/unbolt/hub/SuiteContract.java", "com.unbolt.hub", "java"),
    ("rootforge-manager/app/src/main/java/com/unbolt/manager/SuiteContract.kt", "com.unbolt.manager", "kt"),
    ("home-ux-015/unbolthome/src/com/unbolt/home/SuiteContract.kt", "com.unbolt.home", "kt"),
    ("polyqon-web/extra/com/polyqon/app/SuiteContract.java", "com.polyqon.app", "java"),
    # stemcell-android: not in suite-link contract (no SuiteContract/SuiteEventReceiver); excluded by design
]

def load():
    return json.loads(SPEC.read_text())

def kt(pkg: str, spec: dict) -> str:
    actions = spec["events"]["actions"]
    targets = spec["receivers"]["broadcast"]
    known = spec.get("knownContractVersions", [0,1,2])
    receipt = spec["events"]["receipt"]
    req = spec["events"]["requiredExtras"]
    opt = spec["events"].get("optionalExtras", [])
    lines = [
        "// SPDX-License-Identifier: GPL-3.0-or-later",
        "// Copyright 2026, Unbolt Inc.",
        "// Generated from unbolt-dev/spec/suite-link.json by tools/gen_suite_link.py — do not hand-edit.",
        "",
        f"package {pkg}",
        "",
        "object SuiteContract {",
        f"    const val CONTRACT_VERSION = {spec['contractVersion']}",
        f"    const val CONTRACT_MIN_VERSION = {spec.get('contractMinVersion', 1)}",
        f"    val KNOWN_CONTRACT_VERSIONS = intArrayOf({', '.join(map(str, known))})",
        f"    const val THEME_PERMISSION = \"{spec['polyqonThemeProvider']['permission']}\"",
        f"    const val EVENT_SCHEMA = \"{spec['events']['schema']}\"",
        f"    const val RECEIPTS_PREFS = \"{receipt['prefsName']}\"",
        "",
        "    object Action {",
    ]
    for k, v in actions.items():
        lines.append(f"        const val {k} = \"{v}\"")
    lines += [
        "    }",
        "",
        "    object Extra {",
        '        const val SOURCE = "source"',
        '        const val EVENT_ID = "event_id"',
        '        const val CONTRACT_VERSION = "contractVersion"',
        '        const val PACK_ID = "pack_id"',
        '        const val HOST = "host"',
        '        const val RESULT = "result"',
        '        const val MESSAGE = "message"',
        '        const val TS = "ts"',
        "    }",
        "",
        "    data class Target(val pkg: String, val cls: String)",
        "    val BROADCAST_TARGETS = listOf(",
    ]
    for t in targets:
        lines.append(f"        Target(\"{t['pkg']}\", \"{t['class']}\"),")
    lines += [
        "    )",
        "",
        "    fun isKnownContractVersion(v: Int): Boolean = KNOWN_CONTRACT_VERSIONS.contains(v)",
        "    fun isSupportedContractVersion(v: Int): Boolean = v in CONTRACT_MIN_VERSION..CONTRACT_VERSION || isKnownContractVersion(v)",
        "}",
        "",
    ]
    return "\n".join(lines)

def java(pkg: str, spec: dict) -> str:
    actions = spec["events"]["actions"]
    targets = spec["receivers"]["broadcast"]
    known = spec.get("knownContractVersions", [0,1,2])
    receipt = spec["events"]["receipt"]
    lines = [
        "// SPDX-License-Identifier: GPL-3.0-or-later",
        "// Copyright 2026, Unbolt Inc.",
        "// Generated from unbolt-dev/spec/suite-link.json by tools/gen_suite_link.py — do not hand-edit.",
        "",
        f"package {pkg};",
        "",
        "public final class SuiteContract {",
        "    private SuiteContract() {}",
        "",
        f"    public static final int CONTRACT_VERSION = {spec['contractVersion']};",
        f"    public static final int CONTRACT_MIN_VERSION = {spec.get('contractMinVersion', 1)};",
        f"    public static final int[] KNOWN_CONTRACT_VERSIONS = new int[] {{{', '.join(map(str, known))}}};",
        f"    public static final String THEME_PERMISSION = \"{spec['polyqonThemeProvider']['permission']}\";",
        f"    public static final String EVENT_SCHEMA = \"{spec['events']['schema']}\";",
        f"    public static final String RECEIPTS_PREFS = \"{receipt['prefsName']}\";",
        "",
        "    public static final class Action {",
        "        private Action() {}",
    ]
    for k, v in actions.items():
        lines.append(f"        public static final String {k} = \"{v}\";")
    lines += [
        "    }",
        "",
        "    public static final class Extra {",
        "        private Extra() {}",
        '        public static final String SOURCE = "source";',
        '        public static final String EVENT_ID = "event_id";',
        '        public static final String CONTRACT_VERSION = "contractVersion";',
        '        public static final String PACK_ID = "pack_id";',
        '        public static final String HOST = "host";',
        '        public static final String RESULT = "result";',
        '        public static final String MESSAGE = "message";',
        '        public static final String TS = "ts";',
        "    }",
        "",
        "    public static final class Target {",
        "        public final String pkg;",
        "        public final String cls;",
        "        public Target(String pkg, String cls) { this.pkg = pkg; this.cls = cls; }",
        "    }",
        "",
        "    public static final Target[] BROADCAST_TARGETS = new Target[] {",
    ]
    for t in targets:
        lines.append(f"        new Target(\"{t['pkg']}\", \"{t['class']}\"),")
    lines += [
        "    };",
        "",
        "    public static boolean isKnownContractVersion(int v) {",
        "        for (int k : KNOWN_CONTRACT_VERSIONS) if (k == v) return true;",
        "        return false;",
        "    }",
        "",
        "    public static boolean isSupportedContractVersion(int v) {",
        "        return (v >= CONTRACT_MIN_VERSION && v <= CONTRACT_VERSION) || isKnownContractVersion(v);",
        "    }",
        "}",
        "",
    ]
    return "\n".join(lines)

def main():
    check = "--check" in sys.argv
    spec = load()
    ws = ROOT.parent
    bad = []
    for rel, pkg, lang in TARGETS:
        path = ws / rel
        content = kt(pkg, spec) if lang == "kt" else java(pkg, spec)
        if check:
            if not path.exists() or path.read_text() != content:
                bad.append(rel)
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content)
            print("wrote", rel)
    if check and bad:
        print("out of date:", *bad, file=sys.stderr)
        sys.exit(1)
    if check:
        print("ok")

if __name__ == "__main__":
    main()
