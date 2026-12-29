package com.unbolt.dev

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LabEntry(
    val id: Long,
    val timestamp: String,
    val type: String,
    val target: String,
    val text: String,
    val rootMode: String,
    val status: String = "OPEN",
    val crashes: String = "",
    val photoUri: String = ""
)

object DevLab {
    private fun dbFile(filesDir: File): File = File(filesDir, "builder_lab_entries.json")

    fun loadEntries(filesDir: File): List<LabEntry> = runCatching {
        val f = dbFile(filesDir)
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LabEntry(
                id = o.optLong("id"),
                timestamp = o.optString("timestamp"),
                type = o.optString("type", "IDEA"),
                target = o.optString("target", "Suite"),
                text = o.optString("text"),
                rootMode = o.optString("rootMode", "KSU-Next"),
                status = o.optString("status", "OPEN"),
                crashes = o.optString("crashes"),
                photoUri = o.optString("photoUri")
            )
        }
    }.getOrDefault(emptyList())

    private fun saveEntries(filesDir: File, list: List<LabEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("timestamp", e.timestamp)
                put("type", e.type)
                put("target", e.target)
                put("text", e.text)
                put("rootMode", e.rootMode)
                put("status", e.status)
                put("crashes", e.crashes)
                put("photoUri", e.photoUri)
            })
        }
        dbFile(filesDir).writeText(arr.toString(2))
    }

    fun addEntry(
        filesDir: File,
        type: String,
        target: String,
        text: String,
        rootMode: String,
        diag: DiagnosticReport = DiagnosticReport(),
        photoUri: String = ""
    ): List<LabEntry> {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val updated = loadEntries(filesDir) + LabEntry(
            id = System.currentTimeMillis(),
            timestamp = ts,
            type = type,
            target = target,
            text = text,
            rootMode = rootMode,
            status = "OPEN",
            crashes = diag.crashes,
            photoUri = photoUri
        )
        saveEntries(filesDir, updated)
        return updated
    }

    fun cycleStatus(filesDir: File, id: Long): List<LabEntry> {
        val nextMap = mapOf("OPEN" to "IN PROGRESS", "IN PROGRESS" to "FIXED", "FIXED" to "OPEN")
        val updated = loadEntries(filesDir).map {
            if (it.id == id) it.copy(status = nextMap[it.status] ?: "OPEN") else it
        }
        saveEntries(filesDir, updated)
        return updated
    }

    fun deleteEntry(filesDir: File, id: Long): List<LabEntry> {
        val updated = loadEntries(filesDir).filterNot { it.id == id }
        saveEntries(filesDir, updated)
        return updated
    }

    fun syncWithPartner(filesDir: File, partnerIp: String, runRoot: (String) -> String): Pair<List<LabEntry>, String> {
        val local = loadEntries(filesDir)
        val shared = File("/sdcard/Download/unbolt_partner_lab.json")
        if (partnerIp.isNotBlank()) {
            runRoot("adb connect ${partnerIp.trim()}:5555 >/dev/null 2>&1 && adb -s ${partnerIp.trim()}:5555 pull /sdcard/Download/unbolt_partner_lab.json /sdcard/Download/unbolt_partner_remote.json >/dev/null 2>&1")
        }
        val merged = LinkedHashMap<Long, LabEntry>()
        listOf(shared, File("/sdcard/Download/unbolt_partner_remote.json")).forEach { f ->
            if (f.exists()) runCatching {
                val arr = JSONArray(f.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val item = LabEntry(
                        id = o.optLong("id"),
                        timestamp = o.optString("timestamp"),
                        type = o.optString("type", "IDEA"),
                        target = o.optString("target", "Suite"),
                        text = o.optString("text"),
                        rootMode = o.optString("rootMode", "KSU-Next"),
                        status = o.optString("status", "OPEN"),
                        crashes = o.optString("crashes"),
                        photoUri = o.optString("photoUri")
                    )
                    merged[item.id] = item
                }
            }
        }
        local.forEach { merged[it.id] = it }
        val result = merged.values.toList()
        saveEntries(filesDir, result)
        runCatching { shared.writeText(dbFile(filesDir).readText()) }
        if (partnerIp.isNotBlank()) {
            runRoot("adb -s ${partnerIp.trim()}:5555 push /sdcard/Download/unbolt_partner_lab.json /sdcard/Download/unbolt_partner_lab.json >/dev/null 2>&1")
        }
        return result to "Synced ${result.size} lab items"
    }
}
