package com.unbolt.dev

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.rememberCoroutineScope
import org.json.JSONArray
import org.json.JSONObject

data class IncomingUserReport(
    val id: String,
    val timestamp: String,
    val reporterDevice: String,
    val osVersion: String,
    val rootMode: String,
    val targetApp: String,
    val targetAppVersion: String,
    val category: String,
    val description: String,
    val imageUri: String
)

object CommunityReportStore {
    private fun storeFile(filesDir: File): File = File(filesDir, "community_reports.json")

    fun loadAll(filesDir: File): List<IncomingUserReport> = runCatching {
        val f = storeFile(filesDir)
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            IncomingUserReport(
                id = o.optString("id", "$i"),
                timestamp = o.optString("timestamp", ""),
                reporterDevice = o.optString("reporterDevice", "Unknown Device"),
                osVersion = o.optString("osVersion", "Unknown OS"),
                rootMode = o.optString("rootMode", "Unknown"),
                targetApp = o.optString("targetApp", "Unbolt Suite"),
                targetAppVersion = o.optString("targetAppVersion", "Unknown"),
                category = o.optString("category", "BUG"),
                description = o.optString("description", ""),
                imageUri = o.optString("imageUri", "")
            )
        }
    }.getOrDefault(emptyList())

    fun saveReport(filesDir: File, report: IncomingUserReport) {
        val existing = loadAll(filesDir).toMutableList()
        existing.add(0, report)
        val arr = JSONArray()
        existing.take(60).forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("timestamp", r.timestamp)
                put("reporterDevice", r.reporterDevice)
                put("osVersion", r.osVersion)
                put("rootMode", r.rootMode)
                put("targetApp", r.targetApp)
                put("targetAppVersion", r.targetAppVersion)
                put("category", r.category)
                put("description", r.description)
                put("imageUri", r.imageUri)
            })
        }
        storeFile(filesDir).writeText(arr.toString(2))
    }

    fun ingestIntent(context: Context, filesDir: File, intent: Intent?): Boolean {
        if (intent == null || intent.action != Intent.ACTION_SEND) return false
        val rawText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (rawText.isBlank() && streamUri == null) return false

        // Persist a local copy of any shared screenshot so URI permissions never expire
        var savedImgPath = ""
        if (streamUri != null) {
            runCatching {
                val imgDir = File(filesDir, "report_shots").apply { mkdirs() }
                val outFile = File(imgDir, "shot_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(streamUri)?.use { inp ->
                    outFile.outputStream().use { out -> inp.copyTo(out) }
                }
                if (outFile.exists() && outFile.length() > 0) savedImgPath = Uri.fromFile(outFile).toString()
            }
        }

        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val parsed = runCatching { JSONObject(rawText) }.getOrNull()
        val report = if (parsed != null && parsed.has("description")) {
            IncomingUserReport(
                id = "${System.currentTimeMillis()}",
                timestamp = parsed.optString("timestamp", ts),
                reporterDevice = parsed.optString("device", "Unknown Device"),
                osVersion = parsed.optString("os", "Unknown OS"),
                rootMode = parsed.optString("root", "Unknown"),
                targetApp = parsed.optString("app", "Unbolt Suite"),
                targetAppVersion = parsed.optString("appVersion", "Not Installed"),
                category = parsed.optString("category", "BUG"),
                description = parsed.optString("description", rawText),
                imageUri = savedImgPath
            )
        } else {
            IncomingUserReport(
                id = "${System.currentTimeMillis()}",
                timestamp = ts,
                reporterDevice = intent.getStringExtra("unbolt_device") ?: "Community Device",
                osVersion = intent.getStringExtra("unbolt_os") ?: "Android",
                rootMode = intent.getStringExtra("unbolt_root") ?: "User/Root",
                targetApp = intent.getStringExtra("unbolt_app") ?: "Unbolt Suite",
                targetAppVersion = intent.getStringExtra("unbolt_app_ver") ?: "Unknown",
                category = intent.getStringExtra("unbolt_cat") ?: "BUG",
                description = rawText.ifBlank { "(Screenshot attached without text note)" },
                imageUri = savedImgPath
            )
        }
        saveReport(filesDir, report)
        return true
    }

    fun scanInstalledSuite(context: Context): List<Pair<String, String>> {
        val suite = listOf(
            "Home" to "com.unbolt.home",
            "Hub" to "com.unbolt.hub",
            "Manager" to "com.unbolt.manager",
            "PolyQon" to "com.polyqon.app",
            "Xposed" to "com.polyqon.xposed",
            "Debug" to "com.unbolt.debug",
            "Dev" to "com.unbolt.dev"
        )
        val pm = context.packageManager
        return suite.map { (label, pkg) ->
            val ver = runCatching {
                val info = if (Build.VERSION.SDK_INT >= 33) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                "v${info.versionName ?: "?"}"
            }.getOrElse { "Not Installed" }
            label to ver
        }
    }
}

@Composable
fun CommunityReportsTab(
    filesDir: File,
    refreshTick: Int,
    onPushToPrompt: (String, String) -> Unit
) {
    val ctx = LocalContext.current
    var category by remember { mutableStateOf("bug") }
    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var attachBuild by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ready = details.trim().length >= 8 && !sending

    Column(
        Modifier.fillMaxSize().smoothScrollLayer().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DevGlassCard(accentStart = DevColors.AlertRose, accentEnd = DevColors.BuilderAmber) {
            DevSectionBar(DevColors.AlertRose, "Send a bug report", "Straight to the Unbolt maintainers — no account, no email app")

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("bug" to "Bug", "crash" to "Crash", "idea" to "Idea", "other" to "Other").forEach { (id, label) ->
                    val sel = category == id
                    Box(
                        Modifier.weight(1f).clip(CircleShape)
                            .background(if (sel) DevColors.AlertRose.copy(0.20f) else DevColors.BgVoid)
                            .border(1.dp, if (sel) DevColors.AlertRose else DevColors.BorderSubtle, CircleShape)
                            .oneUiPressScale().snappyClick { category = id }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) DevColors.AlertRose else DevColors.TextSecondary,
                            fontSize = 11.5.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 90) title = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Short title — what broke?", color = DevColors.TextMuted, fontSize = 12.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(color = DevColors.TextPrimary, fontSize = 13.sp),
                colors = fieldColors(),
            )

            OutlinedTextField(
                value = details,
                onValueChange = { if (it.length <= 1200) details = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
                maxLines = 9,
                placeholder = { Text("What were you doing, what did you expect, what happened instead?", color = DevColors.TextMuted, fontSize = 12.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(color = DevColors.TextPrimary, fontSize = 13.sp),
                colors = fieldColors(),
            )
            Text("${details.length}/1200", color = DevColors.TextMuted, fontSize = 10.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End)

            OutlinedTextField(
                value = contact,
                onValueChange = { if (it.length <= 120) contact = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Contact for a reply — optional (email / Telegram)", color = DevColors.TextMuted, fontSize = 12.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(color = DevColors.TextPrimary, fontSize = 12.5.sp),
                colors = fieldColors(),
            )

            Row(Modifier.fillMaxWidth().oneUiPressScale().snappyClick { attachBuild = !attachBuild },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
                    .background(if (attachBuild) DevColors.ForgeEmerald.copy(0.25f) else DevColors.BgVoid)
                    .border(1.dp, if (attachBuild) DevColors.ForgeEmerald else DevColors.BorderSubtle, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center) {
                    if (attachBuild) Text("✓", color = DevColors.ForgeEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Attach build details", color = DevColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("version · Android · model · One UI — no serial, no paths", color = DevColors.TextMuted, fontSize = 10.5.sp)
                }
            }
            if (attachBuild) {
                Text(CommunityReportSender.contextLine(ctx), color = DevColors.TextSecondary,
                    fontSize = 10.5.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
            }

            if (status != null) {
                Text(status.orEmpty(), color = if (failed) DevColors.AlertRose else DevColors.ForgeEmerald,
                    fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }

            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(if (ready) DevColors.AlertRose.copy(0.22f) else DevColors.BgVoid)
                .border(1.dp, if (ready) DevColors.AlertRose else DevColors.BorderSubtle, RoundedCornerShape(12.dp))
                .oneUiPressScale().snappyClick {
                    if (ready) {
                        sending = true; failed = false; status = "Sending…"
                        scope.launch {
                            val result = CommunityReportSender.send(ctx, category, title, details, contact, attachBuild)
                            sending = false
                            failed = result.isFailure
                            status = result.getOrElse { "Could not send: ${it.message}" }
                            if (result.isSuccess) { title = ""; details = ""; contact = "" }
                        }
                    }
                }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center) {
                Text(
                    when { sending -> "Sending…"; ready -> "Send report"; else -> "Add a few details first" },
                    color = if (ready) DevColors.AlertRose else DevColors.TextMuted,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
            }

            // The prompt composer lives under More; this is the same text with a prompt
            // around it, so it lives here: one report, two destinations.
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(DevColors.SignalPurple.copy(0.14f))
                .border(1.dp, DevColors.SignalPurple.copy(0.5f), RoundedCornerShape(12.dp))
                .oneUiPressScale().snappyClick {
                    val body = buildString {
                        appendLine("[$category] " + title.ifBlank { "Dev report" })
                        appendLine(details.ifBlank { "(no details yet)" })
                        if (attachBuild) appendLine(CommunityReportSender.contextLine(ctx))
                    }
                    onPushToPrompt(title.ifBlank { "Unbolt Dev report" }, body.trim())
                }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center) {
                Text("Copy prompt", color = DevColors.SignalPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun fieldColors() = androidx.compose.material3.TextFieldDefaults.colors(
    focusedContainerColor = DevColors.BgVoid,
    unfocusedContainerColor = DevColors.BgVoid,
    focusedTextColor = DevColors.TextPrimary,
    unfocusedTextColor = DevColors.TextPrimary,
    cursorColor = DevColors.AlertRose,
    focusedIndicatorColor = DevColors.AlertRose,
    unfocusedIndicatorColor = DevColors.BorderSubtle,
)
