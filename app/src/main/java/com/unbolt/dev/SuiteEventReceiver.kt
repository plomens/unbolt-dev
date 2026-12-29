// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.io.File
import org.json.JSONObject

/**
 * Multi-app eventing: no-throw receiver for suite actions. Records idempotent receipts and
 * re-reads current state; never crashes the host. Pair with SuiteLink.
 */
class SuiteEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        var action = ""
        var eventId = ""
        var source = ""
        var packId = ""
        var host = ""
        var contractVersion = 0
        var ts = System.currentTimeMillis()
        try {
            action = intent.action.orEmpty()
            Log.i("SuiteEventReceiver", "got $action")
            val prefs = context.getSharedPreferences("suite_receipts", Context.MODE_PRIVATE)
            eventId = intent.getStringExtra("event_id").orEmpty()
            source = intent.getStringExtra("source").orEmpty()
            packId = intent.getStringExtra("pack_id").orEmpty()
            host = intent.getStringExtra("host").orEmpty()
            ts = if (intent.hasExtra("ts")) intent.getLongExtra("ts", System.currentTimeMillis()) else System.currentTimeMillis()
            contractVersion = intent.getIntExtra("contractVersion", 0)
            if (!SuiteContract.isKnownContractVersion(contractVersion)) {
                Log.w("SuiteEventReceiver", "unknown contractVersion=$contractVersion action=$action source=$source")
            }

            if (eventId.isNotEmpty() && prefs.getString("last_event_id", null) == eventId) {
                Log.i("SuiteEventReceiver", "duplicate event ignored: $eventId")
                appendSuiteEventLog(context, eventId, action, source, packId, host, contractVersion, ts, "duplicate")
                return
            }

            val edit = prefs.edit()
            if (eventId.isNotEmpty()) edit.putString("last_event_id", eventId)
            edit.putString("last_event_action", action)
            edit.putString("last_event_source", source)
            edit.putLong("last_event_at", ts)
            edit.putInt("last_event_contract_version", contractVersion)

            when (action) {
                SuiteLink.ACTION_THEME_CHANGED, SuiteLink.ACTION_THEME_RESET -> {
                    SuiteLink.probePolyQon(context)
                }
                SuiteLink.ACTION_PACK_APPLIED, SuiteLink.ACTION_PACK_REMOVED -> {
                    SuiteLink.probePolyQon(context)
                    if (packId.isNotEmpty()) {
                        edit.putString("last_pack_applied_id", packId)
                        edit.putString("last_pack_applied_host", host)
                        edit.putLong("last_pack_applied_at", ts)
                    }
                }
                SuiteLink.ACTION_PACK_INSTALLED -> {
                    edit.putString("last_pack_installed_id", packId)
                    edit.putString("last_pack_installed_host", host)
                    edit.putLong("last_pack_installed_at", ts)
                    Log.i("SuiteEventReceiver", "pack installed receipt: $packId host=$host")
                }
                else -> Unit
            }
            edit.apply()
            appendSuiteEventLog(context, eventId, action, source, packId, host, contractVersion, ts, "ok")
        } catch (t: Throwable) {
            try { Log.w("SuiteEventReceiver", "event failed", t) } catch (_: Throwable) {}
            appendSuiteEventLog(context, eventId, action, source, packId, host, contractVersion, ts, "error:${t.javaClass.simpleName}")
        }
    }

    companion object {
        const val SUITE_EVENTS_LOG = "suite-events.log"
        private const val MAX_LINES = 200
        private const val MAX_BYTES = 128 * 1024L

        fun appendSuiteEventLog(
            context: Context,
            eventId: String,
            action: String,
            source: String,
            packId: String,
            host: String,
            contractVersion: Int,
            ts: Long,
            result: String,
        ) {
            try {
                val f = File(context.filesDir, SUITE_EVENTS_LOG)
                val rec = JSONObject()
                    .put("event_id", eventId)
                    .put("action", action)
                    .put("source", source)
                    .put("pack_id", packId)
                    .put("host", host)
                    .put("contractVersion", contractVersion)
                    .put("ts", ts)
                    .put("result", result)
                    .toString()
                val line = rec + "\n"
                synchronized(SuiteEventReceiver::class.java) {
                    f.appendText(line)
                    trimSuiteEventLog(f)
                }
            } catch (_: Throwable) {}
        }

        fun readSuiteEventLog(context: Context, limit: Int = MAX_LINES): List<String> {
            return try {
                val f = File(context.filesDir, SUITE_EVENTS_LOG)
                if (!f.exists()) return emptyList()
                val lines = f.readLines().filter { it.isNotBlank() }
                if (lines.size <= limit) lines else lines.takeLast(limit)
            } catch (_: Throwable) { emptyList() }
        }

        fun clearSuiteEventLog(context: Context) {
            try {
                synchronized(SuiteEventReceiver::class.java) {
                    suiteEventLogFile(context).delete()
                }
            } catch (_: Throwable) {}
        }

        fun suiteEventLogFile(context: Context): File = File(context.filesDir, SUITE_EVENTS_LOG)

        private fun trimSuiteEventLog(f: File) {
            try {
                if (!f.exists()) return
                if (f.length() <= MAX_BYTES) {
                    val lines = f.readLines().filter { it.isNotBlank() }
                    if (lines.size <= MAX_LINES) return
                    f.writeText(lines.takeLast(MAX_LINES).joinToString("\n", postfix = "\n"))
                    return
                }
                val lines = f.readLines().filter { it.isNotBlank() }
                f.writeText(lines.takeLast(MAX_LINES).joinToString("\n", postfix = "\n"))
            } catch (_: Throwable) {}
        }
    }
}
