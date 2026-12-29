// SPDX-License-Identifier: GPL-3.0-or-later
package com.unbolt.dev

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Community bug reports: POST to the site's /__report__ intake (rate limited,
 * stored in KV, readable at /__feedback__ behind the admin gate). Only build facts travel —
 * no serial, no paths, no account.
 */
object CommunityReportSender {
    // /api/* on this zone is answered by another route, so the intake posts to the
    // __-prefixed path this worker really serves.
    private const val ENDPOINT = "https://www.getyahrootback.com/__report__"

    fun contextLine(ctx: Context): String {
        val version = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull() ?: "?"
        return buildString {
            append("Dev ").append(version)
            append(" · Android ").append(Build.VERSION.RELEASE).append(" (").append(Build.VERSION.SDK_INT).append(")")
            append(" · ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
            append(" · ").append(OneUiCompatibility.detectOneUiLabel())
        }
    }

    suspend fun send(ctx: Context, type: String, title: String, details: String, contact: String, attachBuild: Boolean): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val composed = buildString {
                if (title.isNotBlank()) append(title.trim()).append("\n\n")
                append(details.trim())
                if (contact.isNotBlank()) append("\n\nreply to: ").append(contact.trim())
                if (attachBuild) append("\n\n---\n").append(contextLine(ctx))
            }
            val payload = JSONObject()
                .put("name", if (contact.isBlank()) "Unbolt Dev" else contact.trim())
                .put("type", type)
                .put("message", composed)
                .put("website", "")
            val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 15000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "UnboltDev/" + (runCatching {
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                }.getOrNull() ?: "?"))
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) error("HTTP $code ${body.take(120)}")
            if (body.contains("\"ok\":false")) error(body.take(120))
            "Sent — thanks. It lands in the Unbolt inbox."
        }
    }
}
