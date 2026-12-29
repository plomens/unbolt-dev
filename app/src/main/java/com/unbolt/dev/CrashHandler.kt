package com.unbolt.dev

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Last-resort crash handler (): Dev had none, so a release
 * crash vanished with only logcat. Same shape as the other apps: write the full
 * stack trace to a file, show a short dialog with the log path, exit non-zero.
 */
object CrashHandler {
    private const val TAG = "UnboltDev"
    private const val EXIT_CODE = 10
    private const val DIALOG_GRACE_MS = 15_000L

    @Volatile private var appContext: Context? = null
    @Volatile private var activity: Activity? = null

    fun install(app: Application) {
        appContext = app.applicationContext
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { activity = a }
            override fun onActivityDestroyed(a: Activity) { if (activity === a) activity = null }
            override fun onActivityCreated(a: Activity, state: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
        })
        Thread.setDefaultUncaughtExceptionHandler { thread, error -> handle(thread, error) }
    }

    private fun handle(thread: Thread, error: Throwable) {
        Log.e(TAG, "FATAL on ${thread.name}", error)
        val logFile = runCatching { writeLog(thread, error) }.getOrNull()
        val act = activity
        if (logFile == null || act == null) exitProcess(EXIT_CODE)
        // A crash must never leave a half-dead app: the watchdog exits even if the
        // dialog is ignored or the crashed thread was the one that shows windows.
        Thread {
            Thread.sleep(DIALOG_GRACE_MS)
            exitProcess(EXIT_CODE)
        }.apply { isDaemon = true }.start()
        val show = Runnable {
            runCatching {
                AlertDialog.Builder(act)
                    .setTitle("Unbolt Dev crashed")
                    .setMessage(
                        "${error.javaClass.simpleName}: ${error.message ?: "no message"}\n\n" +
                            "Log saved to:\n${logFile.absolutePath}"
                    )
                    .setPositiveButton("Exit") { _, _ -> exitProcess(EXIT_CODE) }
                    .setCancelable(false)
                    .show()
            }.onFailure { exitProcess(EXIT_CODE) }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) show.run() else act.runOnUiThread(show)
    }

    private fun writeLog(thread: Thread, error: Throwable): File {
        val context = appContext ?: error("CrashHandler not installed")
        val dir = File(context.filesDir, "crashes").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val file = File(dir, "crash-$stamp.txt")
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        file.writeText(
            buildString {
                appendLine("version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("device: ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})")
                appendLine("thread: ${thread.name}")
                appendLine()
                append(trace)
            }
        )
        return file
    }
}
