// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright 2026, Unbolt Inc.

package com.unbolt.dev

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a real `ubpack/1` archive — the only format Unpaq installs.
 *
 * Until 0.1.27 Dev's export was a flat JSON document wearing a `.ubpack` name, so
 * every hand-off died in Unpaq's validator. This writer emits the same structure
 * Unpaq validates (`data/PackArchive.kt`) and bombs out loudly if the two ever
 * drift again:
 *
 *   manifest.json · tokens.json · objects/<id>.json · signature.json (last entry)
 *
 * The signature payload is byte-identical to `unbolt-dev/tools/ubpack.py`:
 *
 *   ubpack-signature/1\n<keyId>\n<sha256>  <entry>\n   (sorted, signature excluded)
 *
 * A pack can only be signed with a key the caller supplies (PKCS#8 EC). The release
 * key never ships in the app; a developer key produces a pack Unpaq shows as
 * "unverified key", which is honest and still installs.
 */
object PackWriter {

    const val SCHEMA = "ubpack/1"
    const val PAYLOAD_HEADER = "ubpack-signature/1"
    const val SIGNATURE_ENTRY = "signature.json"
    const val SIGNATURE_ALG = "ecdsa-p256-sha256"

    /**
     * The object ids Unpaq knows (mirrors `spec/objects.json`). A workspace preset can
     * carry a Dev-only id such as `unbolt.manager.status`; shipping that in the manifest
     * makes Unpaq refuse the pack with "unknown object", which is exactly what happened
     * on 2026-12-07. Unknown ids fall back to the host's card.
     */
    private val KNOWN_OBJECTS = setOf(
        "desktop.dock",
        "desktop.page_card",
        "desktop.tab_rail",
        "home.appicon",
        "home.dock",
        "home.folder",
        "home.label",
        "home.page_dots",
        "home.search",
        "home.widget_frame",
        "hub.dock",
        "hub.hero_card",
        "hub.section_label",
        "hub.tab_strip",
        "hub.tool_card",
        "hub.wordmark",
        "manager.accent_swatch",
        "manager.action_tile",
        "manager.diag_row",
        "manager.root_pill",
        "manager.screen_card",
        "manager.switch_row",
        "polyqon.app.card",
        "polyqon.app.chip",
        "polyqon.app.community_card",
        "polyqon.app.dock",
        "polyqon.app.empty_state",
        "polyqon.app.header",
        "polyqon.app.preset_tile",
        "polyqon.app.row",
        "polyqon.app.search",
        "polyqon.app.slider",
        "polyqon.app.tabbar",
        "polyqon.app.toggle",
        "polyqon.sysui.bootanim",
        "polyqon.sysui.brightness.slider",
        "polyqon.sysui.lockscreen.clock",
        "polyqon.sysui.nav.pill",
        "polyqon.sysui.notification.card",
        "polyqon.sysui.qs.tile",
        "polyqon.sysui.statusbar.clock",
        "polyqon.sysui.volume.panel",
    )

    /** Exactly Unpaq's TOKEN_KEYS — the validator rejects anything else. */
    private val TOKEN_KEYS = setOf(
        "bg", "bg_alt", "surface", "surface_alt", "surface_high", "line", "text", "dim",
        "muted", "primary", "on_primary", "secondary", "tertiary",
        "accent_1", "accent_2", "accent_3", "accent_4", "accent_5", "accent_6",
        "radius", "spring_stiffness", "spring_damping", "duration_ms",
    )

    data class Written(val file: File, val keyId: String?, val bytes: Long)

    /**
     * Builds the pack from the workspace document Dev already produces.
     *
     * @param workspace the `unbolt.ubpack.v2` JSON the Export buttons used to write
     * @param keyFile   PKCS#8 EC private key, or null to write an unsigned archive
     * @return the written file and the signing key id (null when unsigned)
     */
    fun write(context: Context, workspace: JSONObject, keyFile: File?, keyId: String = "dev-key"): Written {
        val props = workspace.optJSONObject("props") ?: JSONObject()
        val palette = workspace.optString("palette").ifBlank { "workspace" }
        val slug = palette.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val declaredObject = workspace.optString("objectId").ifBlank { "polyqon.app.card" }
        val objectId = if (declaredObject in KNOWN_OBJECTS) declaredObject else "polyqon.app.card"

        val tokens = linkedMapOf(
            "bg" to "#0B1020", "bg_alt" to "#0E1428", "surface" to "#141A2E",
            "surface_alt" to "#171E36", "surface_high" to "#1B2340", "line" to "#2A3559",
            "text" to "#E8ECFF", "dim" to "#9AA6CC", "muted" to "#6B769B",
            "primary" to "#4F7DFF", "on_primary" to "#08101F", "secondary" to "#B183FF",
            "tertiary" to "#22D3EE",
            "accent_1" to "#4F7DFF", "accent_2" to "#B183FF", "accent_3" to "#22D3EE",
            "accent_4" to "#4ADE80", "accent_5" to "#FFC46B", "accent_6" to "#FF6A3D",
            "radius" to "18", "spring_stiffness" to "500", "spring_damping" to "0.82",
            "duration_ms" to "240",
        )
        props.optDouble("corner", Double.NaN).takeIf { !it.isNaN() }?.let {
            tokens["radius"] = it.toInt().toString()
        }
        check(tokens.keys.all { it in TOKEN_KEYS }) { "token key outside Unpaq's list" }

        val manifest = JSONObject().apply {
            put("schema", SCHEMA)
            put("id", "com.unbolt.pack.$slug")
            put("name", palette.replaceFirstChar { it.uppercase() } + " Workspace")
            put("version", "1.0.0")
            put("author", "Unbolt Dev")
            put("description", "Built in Unbolt Dev from the $palette workspace.")
            put("license", "GPL-3.0-or-later")
            put("mode", "dark")
            // Tool-side floor: an older Unpaq refuses with a readable reason.
            put("tool", JSONObject().put("minUnpaq", "0.1.0"))
            put("hosts", JSONArray().apply {
                listOf("polyqon-app", "polyqon-module", "unbolt-hub", "unbolt-manager", "unbolt-home")
                    .forEach { put(JSONObject().put("id", it)) }
            })
            put("objects", JSONArray().put(objectId))
            put("assets", JSONObject().put("files", JSONArray()))
            put("tags", JSONArray().put(slug).put("unbolt").put("dev"))
        }
        val objectBody = JSONObject().apply {
            put("object", objectId)
            put("props", props)
            put("source", JSONObject().put("schema", workspace.optString("schema")))
        }

        val entries = linkedMapOf<String, ByteArray>(
            "manifest.json" to manifest.toString(2).toByteArray(),
            "tokens.json" to JSONObject(tokens.toMap()).toString(2).toByteArray(),
            "objects/$objectId.json" to objectBody.toString(2).toByteArray(),
        )

        val signedId = keyFile?.let { file ->
            val digests = entries.mapValues { (_, bytes) -> sha256(bytes) }
            entries[SIGNATURE_ENTRY] = JSONObject().apply {
                put("alg", SIGNATURE_ALG)
                put("keyId", keyId)
                put("files", JSONObject(digests as Map<*, *>))
                put("sig", Base64.getEncoder().encodeToString(sign(payload(digests, keyId), file)))
            }.toString(2).toByteArray()
            keyId
        }

        val dir = File(
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
            "UnboltPacks",
        ).apply { mkdirs() }
        val out = File(dir, "$slug-1.0.0.ubpack")
        ZipOutputStream(FileOutputStream(out)).use { zip ->
            // signature.json must be last: Unpaq streams the archive and expects it there.
            val order = entries.keys.sortedWith(compareBy({ it == SIGNATURE_ENTRY }, { it }))
            for (name in order) {
                val info = ZipEntry(name).apply { time = 0L }
                zip.putNextEntry(info)
                zip.write(entries.getValue(name))
                zip.closeEntry()
            }
        }
        return Written(out, signedId, out.length())
    }

    /** Shares a written pack straight into Unpaq when it is installed, else the chooser. */
    fun share(context: Context, written: Written) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", written.file)
        val base = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val unpaq = context.packageManager.getLaunchIntentForPackage("com.unbolt.unpaq")
        val intent = if (unpaq != null) {
            Intent(base).setClassName("com.unbolt.unpaq", "com.unbolt.unpaq.PackOpenActivity")
        } else {
            Intent.createChooser(base, "Open the pack with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun payload(digests: Map<String, String>, keyId: String): ByteArray {
        val sb = StringBuilder(PAYLOAD_HEADER).append('\n').append(keyId).append('\n')
        digests.keys.sorted().forEach { name -> sb.append(digests[name]).append("  ").append(name).append('\n') }
        return sb.toString().toByteArray()
    }

    /**
     * Signs with a PKCS#8 EC key. Accepts PEM ("BEGIN PRIVATE KEY") or raw DER, so the
     * file a developer picks from storage works as-is.
     */
    private fun sign(payload: ByteArray, keyFile: File): ByteArray {
        val raw = keyFile.readBytes()
        val der = if (String(raw, Charsets.US_ASCII).contains("BEGIN")) pemToDer(raw) else raw
        val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(der))
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(key)
            update(payload)
            sign()
        }
    }

    private fun pemToDer(raw: ByteArray): ByteArray {
        val body = String(raw, Charsets.US_ASCII)
            .replace(Regex("-----[A-Z ]+-----"), "")
            .replace(Regex("\\s"), "")
        return Base64.getDecoder().decode(body)
    }
}
