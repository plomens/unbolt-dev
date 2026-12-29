# Unbolt Dev

Unbolt Dev is the suite's on-device design and diagnostics app: an icon lab, a native-widget
studio, a workspace/pack editor, a prompt composer, a root sandbox, a device/RRO
diagnostics panel, and a community-report inbox. It is a **power tool**: most actions read or
write system state through `su`, so it is intended for rooted Samsung devices running One UI.

| | |
|---|---|
| Package | `com.unbolt.dev` (debug builds install as `com.unbolt.dev.local`) |
| Version | 1.2.40 (versionCode 160) |
| SDK | minSdk 34, targetSdk 35, compileSdk 35, Java 17 |
| UI | Jetpack Compose (Material 3), single activity |
| Signing | family cert `CN=PolyQon` for release; debug is auto-signed |

## Build

```bash
# debug APK (installs alongside the release build as com.unbolt.dev.local)
ANDROID_HOME=/usr/lib/android-sdk ./gradlew :app:assembleDebug

# signed release
./gradlew :app:assembleRelease
```

`rebuild.sh` is the on-device build script: it runs `./gradlew assembleDebug` and installs
and starts the debug APK through `su`.

Release signing is optional at build time: `app/build.gradle.kts` resolves the keystore from
`UNBOLT_KEYSTORE`, then `storeFile` in `keystore.properties`. With no keystore present the
release build is unsigned (and `assembleRelease` still runs `lintVital`). Keystore material
is not distributed with this repository.

## Layout

```
app/src/main/                       AndroidManifest, resources, native code and Kotlin sources
app/src/main/java/com/unbolt/dev/   Kotlin sources: labs, tabs, widget engine, pack tools, suite bridges
spec/                               pack, keyset, updater and suite-link contracts
tools/                              pack build/sign/verify, catalogue signing, Maestro flows
rebuild.sh                          on-device debug build and install
```

## Contracts and gates

The `.ubpack` contract is defined in `spec/UBPACK.md` and validated by the pack tooling:

```bash
python3 tools/ubpack.py selftest     # build -> verify -> tamper -> reject
```

`tools/ubpack.py` creates, signs, verifies and self-tests `.ubpack` files.
`tools/sign_catalogue.py` signs and verifies the catalogue envelope, `tools/pack.sh` packages
Dev workspaces, `tools/gen_suite_link.py` generates `SuiteContract.kt` from
`spec/suite-link.json`, and `tools/audit-dev.sh` runs repository checks. Contract documents
live in `spec/`: `UBPACK.md`, `KEYSET.md`, `suite-receipts.md`, `UPDATER-MANIFEST.md` and
`RECONCILE-UTHEME-UBPACK.md`.

## Permissions and constraints

- `QUERY_ALL_PACKAGES` — the suite matrix and diagnostics enumerate installed apps.
- `MANAGE_EXTERNAL_STORAGE` / media read — exports land in public `Download/…`. Android 11+
  requires all-files access for that; without it the export path reports an error string rather
  than throwing.
- Root actions go through `su`. Without root the sandbox/diagnostics panels degrade to read-only
  or "Restricted" states.
- The app runs on Samsung devices and rooted phones; an unsupported, unrooted phone shows
  "Private Builder Lab — Unauthorized Node".
- Backup is disabled in the manifest (`android:allowBackup="false"`): diagnostics, receipts
  and signed packs stay on the phone.

## Licence

GPL-3.0-or-later — see `LICENSE` and `NOTICE`. "Unbolt", "Unbolt Dev" and the
other Unbolt product names are trademarks of Unbolt Inc.; the GPL grants rights
to the code, not the brand.
