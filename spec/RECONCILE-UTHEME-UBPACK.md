# Reconciliation: `.utheme` vs `.ubpack`

**Decision (2026-12-01): `.ubpack` (UBPACK v1, schema `ubpack/1`) is the single
canonical pack format. `.utheme` is legacy, kept only for backward compatibility.**

## What `.utheme` is (Unbolt Dev, `SuiteBridge.kt`)
- Schema `unbolt-suite-bundle-v1`, filename `*.utheme.json`.
- Carries a *bundle*, not a pack: `accent`, `icon_spec`, `widget_preset`, `targets`
  (`com.polyqon.app`, `com.unbolt.home`, `org.kustom.widget`), plus it writes a matching
  adaptive **icon pack** and **KWGT** widget next to it.
- Written to `Download/UnboltSuiteBundles/<name>/`.

## What `.ubpack` is (UBPACK v1, `spec/UBPACK.md`)
- One zip: `manifest.json` + `tokens.json` + `objects/*.json` + optional `assets/` + `preview.png` + `signature.json`.
- Schema `ubpack/1`, registry-driven object ids/props, per-asset sha256, ECDSA P-256 signature, caps.
- Data only; no code path.
- Consumed by **PolyQon** `.PackImportActivity` → `files/design/active.ubpack`, and by **Hub**
  `HubPacks.install`, Manager, Home. Verified in source; runtime application unverified on-device.

## Findings
1. **PolyQon has no `.utheme` reader.** `grep utheme` over `polyqon-web/apk|extra|assets` = 0 hits.
   The `.utheme` json Dev writes to `targets: ["com.polyqon.app", …]` is read by nothing. PolyQon
   theming actually works through the separate `SuiteBridge` path (write PolyQon theme XML to
   `THEME_DIR`, `cmd overlay fabricate`, `setenforce` dance, enable overlays, re-attach at boot).
2. Two *different* PolyQon mechanisms coexist: **overlay fabrication** (`.utheme`+root) vs
   **design packs** (`.ubpack`, data-only). They are not the same layer and currently not bridged.
3. `.utheme` has no signature/schema registry and no host-side validation.

## What to do (safe, no publish)
- Keep `.utheme` writing as-is; stop documenting it as a PolyQon pack. Rename consumer-wise to
  "Unbolt Suite Bundle (icons + widget + accent hint)".
- Ship new theming as `.ubpack`. `PackStore`/`PackCodec` already emit `ubpack/1`.
- Optional bridge: `SuiteBridge` accent → `ubpack/1` token `primary`, emitting a minimal `.ubpack`
  in addition to the overlay path. Not implemented; no consumer needed today.
- Dev→host: `PackStore.pushToHost()` fires `ACTION_VIEW` with a generated pack; hosts already
  register pack receivers. (Staged, not published.)
