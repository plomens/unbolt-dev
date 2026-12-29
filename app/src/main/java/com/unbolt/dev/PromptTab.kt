package com.unbolt.dev

import android.net.Uri
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun presetTitleForTarget(target: String): String = when (target.lowercase()) {
    "polyqon" -> "PolyQon One UI 7 Fix"
    "home" -> "Unbolt Home Fix"
    "hub" -> "Unbolt Hub Fix"
    "manager" -> "Unbolt Manager Fix"
    "debug" -> "Unbolt Debug Fix"
    else -> "${target.replaceFirstChar { it.uppercase() }} Fix"
}

@Composable
fun PromptTab(initialTitle: String, initialPayload: String, runRoot: (String) -> String) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val targets = listOf("polyqon", "home", "hub", "manager", "debug")
    var repoTarget by remember {
        mutableStateOf(targets.firstOrNull { initialTitle.contains(it, ignoreCase = true) } ?: "polyqon")
    }
    var labType by remember { mutableStateOf("BUG") }
    var promptTitle by remember { mutableStateOf(initialTitle.ifBlank { presetTitleForTarget(repoTarget) }) }
    var promptPayload by remember { mutableStateOf(initialPayload) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPhotoPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(DevLab.loadEntries(ctx.filesDir)) }
    var promptStatus by remember { mutableStateOf("Ready to compose, save, share, or copy prompt locally") }
    // Local prompt probe: bounded by PromptBridge's short
    // timeout, so a missing agent shows one plain line instead of hanging the tab.
    var agentOnline by remember { mutableStateOf<Boolean?>(null) }
    var probeTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(probeTick) {
        agentOnline = null
        val online = withContext(Dispatchers.IO) { PromptBridge.isRunning() }
        agentOnline = online
        if (!online) promptStatus = PromptBridge.NOT_RUNNING
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            pendingPhotoUri = uri
            pendingPhotoPath = uri.toString()
            promptStatus = "Attached photo: ${uri.lastPathSegment ?: uri}"
        }
    }

    LaunchedEffect(initialTitle) {
        if (initialTitle.isNotBlank()) {
            promptTitle = initialTitle
            targets.firstOrNull { initialTitle.contains(it, ignoreCase = true) }?.let { repoTarget = it }
        }
    }
    LaunchedEffect(initialPayload) {
        if (initialPayload.isNotBlank()) promptPayload = initialPayload
    }

    val isDark = LocalUnboltDark.current
    val cardBg = if (isDark) DevColors.CardSurface else Color.White
    val chipBg = if (isDark) DevColors.CardElevated else Color(0xFFF1F5F9)
    val textMain = if (isDark) DevColors.TextPrimary else Color(0xFF0F172A)
    val textSub = if (isDark) DevColors.TextSecondary else Color(0xFF475569)
    val borderCol = if (isDark) DevColors.BorderSubtle else Color(0xFFCBD5E1)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(cardBg)
                .border(1.dp, borderCol, RoundedCornerShape(22.dp)).padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DevSectionBar(
                    accent = DevColors.SignalPurple,
                    title = "AI Task & Bug Helper",
                    subtitle = "Select BUG/FIX/IDEA + app target, attach a photo, or copy to clipboard"
                )

                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("BUG" to DevColors.AlertRose, "FIX" to DevColors.BuilderAmber, "IDEA" to DevColors.TelemetryCyan).forEach { (t, c) ->
                            val sel = labType == t
                            Box(
                                Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) c.copy(0.20f) else chipBg)
                                    .border(1.dp, if (sel) c else borderCol, RoundedCornerShape(8.dp))
                                    .oneUiPressScale()
                                .snappyClick { labType = t }.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) { Text(t, color = if (sel) c else textSub, style = UnboltType.Button) }
                        }
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .background(DevColors.TelemetryCyan.copy(0.16f))
                            .border(1.dp, DevColors.TelemetryCyan, RoundedCornerShape(8.dp))
                            .oneUiPressScale()
                                .snappyClick { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(if (pendingPhotoPath.isNotBlank()) "Photo OK" else "+ Photo", color = DevColors.TelemetryCyan, style = UnboltType.Button, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    targets.forEach { target ->
                        val sel = repoTarget == target
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                                .background(if (sel) DevColors.SignalPurple.copy(0.20f) else chipBg)
                                .border(1.dp, if (sel) DevColors.SignalPurple else borderCol, RoundedCornerShape(9.dp))
                                .oneUiPressScale()
                                .snappyClick {
                                    repoTarget = target
                                    promptTitle = presetTitleForTarget(target)
                                }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                target,
                                color = if (sel) DevColors.SignalPurple else textSub,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = promptTitle,
                    onValueChange = { promptTitle = it },
                    label = { Text("Task / Bug Title", color = textSub, style = UnboltType.Body) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textMain, unfocusedTextColor = textMain,
                        focusedBorderColor = DevColors.SignalPurple, unfocusedBorderColor = borderCol
                    )
                )

                OutlinedTextField(
                    value = promptPayload,
                    onValueChange = { promptPayload = it },
                    placeholder = { Text("New bug, fix, idea, stack trace, or prompt...", color = textSub, style = UnboltType.Body) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textMain, unfocusedTextColor = textMain,
                        focusedBorderColor = DevColors.TelemetryCyan, unfocusedBorderColor = borderCol
                    )
                )

                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(DevColors.ForgeEmerald.copy(0.18f))
                        .border(1.dp, DevColors.ForgeEmerald, RoundedCornerShape(10.dp))
                        .oneUiPressScale()
                                .snappyClick {
                            val noteText = if (promptPayload.isNotBlank()) promptPayload else promptTitle
                            if (noteText.isNotBlank()) {
                                var savedPhotoPath = pendingPhotoPath
                                if (pendingPhotoUri != null) {
                                    runCatching {
                                        val outDir = File("/sdcard/Download/UnboltIdeas").apply { mkdirs() }
                                        val outImg = File(outDir, "idea_${System.currentTimeMillis()}.png")
                                        pendingPhotoUri?.let { ctx.contentResolver.openInputStream(it) }?.use { inp ->
                                            outImg.outputStream().use { out -> inp.copyTo(out) }
                                        }
                                        savedPhotoPath = outImg.absolutePath
                                    }
                                }
                                entries = DevLab.addEntry(
                                    ctx.filesDir, labType, repoTarget, noteText,
                                    "KSU-Next", DevDiagnostics.fetchBatchedDiagnostics(runRoot), savedPhotoPath
                                )
                                pendingPhotoUri = null; pendingPhotoPath = ""
                                promptStatus = "Saved [$labType] ${repoTarget.uppercase()} entry"
                            }
                        }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Save Entry", color = DevColors.ForgeEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(DevColors.TelemetryCyan.copy(0.16f))
                            .border(1.dp, DevColors.TelemetryCyan, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick {
                                promptStatus = CloudShareHelper.uploadToGoogleDrive(
                                    ctx, ctx.filesDir, labType, repoTarget,
                                    "$promptTitle\n$promptPayload".trim(), pendingPhotoUri, runRoot
                                )
                            }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Upload to Drive", color = DevColors.TelemetryCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(DevColors.SignalPurple.copy(0.18f))
                            .border(1.dp, DevColors.SignalPurple, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick {
                                promptStatus = CloudShareHelper.sendPrompt(
                                    ctx, ctx.filesDir, labType, repoTarget,
                                    "$promptTitle\n$promptPayload".trim(), pendingPhotoUri, runRoot
                                )
                            }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Share prompt", color = DevColors.SignalPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(DevColors.TelemetryCyan.copy(0.16f))
                            .border(1.dp, DevColors.TelemetryCyan, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick {
                                val logs = runRoot("logcat -d -t 80 2>/dev/null").trim()
                                if (logs.isNotBlank()) {
                                    promptPayload = "$promptPayload\n\n--- LOGCAT ---\n$logs".trim()
                                    promptStatus = "Appended last 80 logcat lines"
                                }
                            }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("+ Phone Logs", color = DevColors.TelemetryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }

                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(DevColors.ForgeEmerald.copy(0.16f))
                            .border(1.dp, DevColors.ForgeEmerald, RoundedCornerShape(10.dp))
                            .oneUiPressScale()
                                .snappyClick {
                                val photoNote = if (pendingPhotoPath.isNotBlank()) "\nPhoto: $pendingPhotoPath" else ""
                                val text = "[$repoTarget][$labType] $promptTitle\n\n$promptPayload$photoNote".trim()
                                clipboard.setText(AnnotatedString(text))
                                promptStatus = "Copied [$repoTarget] prompt to clipboard"
                            }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Copy prompt", color = DevColors.ForgeEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                }

                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable { probeTick++ }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(
                            when (agentOnline) {
                                true -> DevColors.ForgeEmerald
                                false -> DevColors.AlertRose
                                null -> DevColors.BuilderAmber
                            }
                        )
                    )
                    Text(
                        when (agentOnline) {
                            true -> "Local prompt service · online (tap to re-check)"
                            false -> "${PromptBridge.NOT_RUNNING} (tap to re-check)"
                            null -> "Checking local prompt service…"
                        },
                        color = textSub, fontSize = 11.sp
                    )
                }
                Text(promptStatus, color = textSub, fontSize = 11.sp)
            }
        }

        entries.sortedByDescending { it.id }.forEach { e ->
            val col = when (e.status) {
                "FIXED" -> DevColors.ForgeEmerald
                "IN PROGRESS" -> DevColors.BuilderAmber
                else -> DevColors.TelemetryCyan
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg)
                    .border(1.dp, borderCol, RoundedCornerShape(14.dp)).padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("[${e.type}] ${e.target}", color = DevColors.TelemetryCyan, style = UnboltType.Button, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            Box(
                                Modifier.clip(RoundedCornerShape(5.dp)).background(col.copy(0.16f))
                                    .oneUiPressScale()
                                .snappyClick { entries = DevLab.cycleStatus(ctx.filesDir, e.id) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) { Text(e.status, color = col, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Use Title", color = DevColors.BuilderAmber, style = UnboltType.Button,
                                modifier = Modifier.oneUiPressScale()
                                .snappyClick {
                                    repoTarget = e.target.lowercase()
                                    promptTitle = presetTitleForTarget(e.target)
                                    promptPayload = e.text
                                }
                            )
                            Text(
                                "Del", color = DevColors.AlertRose, style = UnboltType.Button,
                                modifier = Modifier.oneUiPressScale()
                                .snappyClick { entries = DevLab.deleteEntry(ctx.filesDir, e.id) }
                            )
                        }
                    }
                    Text(e.text, color = textMain, style = UnboltType.Body, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    if (e.photoUri.isNotBlank()) {
                        Text("Attached image: ${e.photoUri.substringAfterLast('/')}", color = DevColors.TelemetryCyan, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}
