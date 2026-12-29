package com.unbolt.dev

import android.content.*
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object CloudShareHelper {
    private fun prep(filesDir: File, cat: String, app: String, note: String, runRoot: (String) -> String): Pair<String, File> {
        val ts = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val diag = runCatching { DevDiagnostics.fetchBatchedDiagnostics(runRoot) }.getOrDefault("")
        val body = "# Unbolt Report [$cat] —$app\n- Device: ${Build.MODEL} (${Build.DISPLAY})\n\n## Notes\n${note.ifBlank { "Diagnostic snapshot" }}\n\n```text\n${diag.toString().take(3000)}\n```"
        val dir = File(filesDir.parentFile ?: filesDir, "cache/reports").apply { mkdirs() }
        val f = File(dir, "Unbolt_${app}_${cat}_$ts.md").apply { writeText(body) }
        return body to f
    }

    private fun share(ctx: Context, base: Intent, pkgs: List<String>, title: String) {
        for (p in pkgs) {
            val targeted = Intent(base).setPackage(p)
            if (runCatching { ctx.startActivity(targeted); true }.getOrDefault(false)) return
        }
        ctx.startActivity(Intent.createChooser(base, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun uploadToGoogleDrive(ctx: Context, filesDir: File, cat: String, app: String, note: String, img: Uri?, runRoot: (String) -> String): String = runCatching {
        val (text, file) = prep(filesDir, cat, app, note, runRoot)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val uris = arrayListOf(uri).apply { if (img != null) add(img) }
        val intent = (if (uris.size > 1) Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
        else Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uri).setType("text/markdown"))
            .putExtra(Intent.EXTRA_SUBJECT, file.name).putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        share(ctx, intent, listOf("com.google.android.apps.docs"), "Upload to Drive")
        "Opened Drive (${file.name})"
    }.getOrElse { "Drive error: ${it.message}" }

    fun sendPrompt(ctx: Context, filesDir: File, cat: String, app: String, note: String, img: Uri?, runRoot: (String) -> String): String = runCatching {
        val (text, file) = prep(filesDir, cat, app, note, runRoot)
        val prompt = "Review this Unbolt Suite ($app — $cat) report/image and help fix it:\n\n$text"
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText("Prompt", prompt))
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = (if (img != null) Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, img)
        else Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri))
            .putExtra(Intent.EXTRA_TEXT, prompt).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        share(ctx, intent, emptyList(), "Share prompt")
        Toast.makeText(ctx, "Copied prompt to clipboard", Toast.LENGTH_SHORT).show()
        "Copied prompt (${file.name})"
    }.getOrElse { "Share error: ${it.message}" }
}
