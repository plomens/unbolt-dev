# Suite receipts schema

Small shared schema for suite event receipts and event log. Source of truth for field names: `spec/suite-link.json` (`events.receipt`), `SuiteContract.kt`, and `SuiteEventReceiver` implementations.

## SharedPreferences receipt (`suite_receipts`)

All suite apps write receipts to `SharedPreferences` name `suite_receipts` (MODE_PRIVATE). Writes are no-throw and idempotent by `event_id`.

| Key | Type | Meaning |
|---|---|---|
| `last_event_id` | string | Last accepted event id; duplicate `event_id` is ignored (dedupe). |
| `last_event_action` | string | Last accepted action (`com.polyqon.app.action.*` / `com.unbolt.unpaq.action.*`). |
| `last_event_source` | string | `source` extra from the sender. |
| `last_event_at` | long (ms) | Event timestamp (`ts` extra, or receive time). |
| `last_event_contract_version` | int | `contractVersion` extra; unknown versions are logged, not fatal. |
| `last_pack_applied_id` | string | Pack id from last PACK_APPLIED/PACK_REMOVED receipt. |
| `last_pack_applied_host` | string | Host package that applied/removed the pack. |
| `last_pack_applied_at` | long (ms) | Timestamp for applied/removed receipt. |
| `last_pack_installed_id` | string | Pack id from last PACK_INSTALLED receipt. |
| `last_pack_installed_host` | string | Host/source for installed receipt. |
| `last_pack_installed_at` | long (ms) | Timestamp for installed receipt. |

Notes:
- `suite-link.json` lists the canonical receipt key subset; implementations may store the superset above. Do not remove canonical keys.
- Receipts are observational state, not security decisions. Signature/integrity gates remain in pack install/apply paths.
- Dedupe: if `event_id` is non-empty and equals stored `last_event_id`, receiver logs duplicate and returns without mutating receipt fields.

## Event log (`files/suite-events.log`, Dev)

Dev keeps a bounded newline-delimited JSON log for debugging/export. Not all apps must implement the log file; receipt prefs are the minimum.

Each line is a JSON object:

```json
{
  "event_id": "string",
  "action": "string",
  "source": "string",
  "pack_id": "string",
  "host": "string",
  "contractVersion": 0,
  "ts": 0,
  "result": "ok|duplicate|error:<Type>"
}
```

Bounds: max 200 lines, max ~128KB (`trimSuiteEventLog`). Oldest lines dropped.

## Verification

- Host apply receipt: after PACK_APPLIED broadcast, Dev `suite_receipts` should contain `last_pack_applied_id=<pack_id>`. Harness checks Dev first, then host receipt prefs via `adb su`.
- Install receipt: after PACK_INSTALLED, Dev `suite_receipts` should contain pack id evidence.
- Export: Dev Suite Events tab exports JSON with `contractVersion`, `trusted_keys`, `receipts`, and `recent_events`.
