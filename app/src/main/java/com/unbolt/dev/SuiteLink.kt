// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri

/**
 * One shared connectivity layer. Constants match `spec/suite-link.json`; status is
 * surfaced instead of silently swallowed (`runCatching` returning null hides *why*
 * a read failed: not installed, permission, version 0, or error).
 */
object SuiteLink {
    // ---- shared constants (keep in lockstep with spec/suite-link.json) ----
    const val CONTRACT_VERSION = 2
    const val POLYQON_PACKAGE = "com.polyqon.app"
    const val THEME_AUTHORITY = "com.polyqon.app.theme"
    val THEME_URI: Uri = Uri.parse("content://$THEME_AUTHORITY/theme")
    const val THEME_PERMISSION = "com.polyqon.app.permission.THEME"
    const val ACTION_THEME_CHANGED = "com.polyqon.app.action.THEME_CHANGED"
    const val ACTION_PACK_APPLIED = "com.polyqon.app.action.PACK_APPLIED"
    const val ACTION_PACK_REMOVED = "com.polyqon.app.action.PACK_REMOVED"
    const val ACTION_THEME_RESET = "com.polyqon.app.action.THEME_RESET"
    const val ACTION_PACK_INSTALLED = "com.unbolt.unpaq.action.PACK_INSTALLED"
    const val ACCENT_COLUMN = "primary"
    const val VERSION_COLUMN = "version"
    const val PACK_SCHEMA = "ubpack/1"
    const val PACK_ACTIVE_FILE = "active.ubpack"
    const val PACK_DEVMODE_FLAG = "devmode.on"
    const val PACK_DESIGN_DIR = "design"

    /** The family pack flag — same file every host reads (Hub, Home, Manager, PolyQon). */
    fun packDevMode(context: Context): Boolean =
        java.io.File(java.io.File(context.filesDir, PACK_DESIGN_DIR), PACK_DEVMODE_FLAG).isFile()

    /** Returns the flag's actual state after the write, never an assumed one. */
    fun setPackDevMode(context: Context, on: Boolean): Boolean = runCatching {
        val dir = java.io.File(context.filesDir, PACK_DESIGN_DIR)
        val flag = java.io.File(dir, PACK_DEVMODE_FLAG)
        if (on) {
            dir.mkdirs()
            flag.writeBytes(ByteArray(0))
        } else {
            flag.delete()
        }
        packDevMode(context)
    }.getOrDefault(packDevMode(context))

    enum class SuiteLinkState { CONNECTED, NOT_INSTALLED, PERMISSION_DENIED, VERSION_ZERO, ERROR, UNKNOWN }

    data class PolyQonLink(
        val state: SuiteLinkState,
        val accent: androidx.compose.ui.graphics.Color? = null,
        val version: Int = 0,
        val detail: String? = null
    )

    fun isPolyQonInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(POLYQON_PACKAGE, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false } catch (_: Throwable) { false }

    /** Structured result — no silent swallow. accent = PolyQon `primary` int when CONNECTED. */
    fun probePolyQon(context: Context): PolyQonLink {
        if (!isPolyQonInstalled(context)) return PolyQonLink(SuiteLinkState.NOT_INSTALLED)
        if (context.checkSelfPermission(THEME_PERMISSION) != PackageManager.PERMISSION_GRANTED)
            return PolyQonLink(SuiteLinkState.PERMISSION_DENIED, detail = "needs $THEME_PERMISSION")
        var cursor: Cursor? = null
        return try {
            cursor = context.contentResolver.query(THEME_URI, null, null, null, null)
            if (cursor == null) return PolyQonLink(SuiteLinkState.ERROR, detail = "null cursor")
            if (!cursor.moveToFirst()) return PolyQonLink(SuiteLinkState.VERSION_ZERO, detail = "provider returned no row")
            val vIdx = cursor.getColumnIndex(VERSION_COLUMN)
            val pIdx = cursor.getColumnIndex(ACCENT_COLUMN)
            val version = if (vIdx >= 0) cursor.getInt(vIdx) else 0
            if (version <= 0) return PolyQonLink(SuiteLinkState.VERSION_ZERO, version = version)
            val accent = if (pIdx >= 0) androidx.compose.ui.graphics.Color(cursor.getInt(pIdx)) else null
            PolyQonLink(SuiteLinkState.CONNECTED, accent = accent, version = version)
        } catch (e: SecurityException) {
            PolyQonLink(SuiteLinkState.PERMISSION_DENIED, detail = e.message)
        } catch (e: Throwable) {
            PolyQonLink(SuiteLinkState.ERROR, detail = e.message ?: e.javaClass.simpleName)
        } finally { cursor?.close() }
    }
}
