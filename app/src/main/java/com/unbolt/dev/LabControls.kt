package com.unbolt.dev

import android.util.Log
import java.io.File

object LabControls {
    private const val TSP1_PATH = "/sys/class/sec/tsp1/input/inhibited"
    private const val NONROOT_FLAG = "/sdcard/.unbolt_force_nonroot"

    val suiteRepos = listOf(
        "PolyQon" to ("polyqon" to "com.polyqon.xposed"),
        "Home" to ("unbolt-home" to "com.unbolt.home"),
        "Hub" to ("unbolt-hub" to "com.unbolt.hub"),
        "Manager" to ("unbolt-manager" to "com.unbolt.manager"),
        "Debug" to ("unbolt-debug" to "com.unbolt.debug")
    )

    // 1. Local APK Deployer & Non-Root Parity Toggle
    fun deployRepoApk(repoFolder: String, pkg: String, runRoot: (String) -> String): String {
        val base = "/data/data/com.termux/files/home/$repoFolder"
        val apk = runRoot("find \"$base/app/build/outputs/apk\" -name '*.apk' 2>/dev/null | head -n1").trim()
        if (apk.isBlank()) return "No built APK found in ~/$repoFolder (run Build first)"
        val localOut = runRoot("pm install -r \"$apk\" && am force-stop $pkg 2>&1").lines().lastOrNull().orEmpty()
        return "Local ($pkg): $localOut"
    }

    fun isNonRootSimActive(): Boolean = File(NONROOT_FLAG).exists()

    fun toggleNonRootSim(runRoot: (String) -> String): Boolean {
        // Debug-only toggle: release builds must not offer the non-root simulation.
        if (!BuildConfig.DEBUG) return false
        val next = !isNonRootSimActive()
        if (next) {
            runRoot("touch $NONROOT_FLAG && settings put global unbolt_force_nonroot 1")
        } else {
            runRoot("rm -f $NONROOT_FLAG && settings put global unbolt_force_nonroot 0")
        }
        return next
    }

    // 2. Fold 6 Inner Touch Guard (tsp1) & Display/DPI Presets
    fun isTsp1Inhibited(runRoot: (String) -> String): Boolean =
        runRoot("cat $TSP1_PATH 2>/dev/null").trim() == "1"

    fun toggleTsp1(runRoot: (String) -> String): String {
        val target = if (isTsp1Inhibited(runRoot)) "0" else "1"
        runRoot("echo $target > $TSP1_PATH 2>/dev/null")
        return if (isTsp1Inhibited(runRoot)) "tsp1 Inner Touch: INHIBITED (Safe)" else "tsp1 Inner Touch: ACTIVE"
    }

    fun applyDisplayPreset(preset: String, runRoot: (String) -> String): String {
        when (preset) {
            "Unfolded" -> runRoot("wm size 2160x1856 && wm density 420")
            "Cover" -> runRoot("wm size 968x2376 && wm density 420")
            "Slab" -> runRoot("wm size 1080x2400 && wm density 440")
            else -> runRoot("wm size reset && wm density reset")
        }
        return "Display preset applied: $preset"
    }

    fun setAnimScale(scale: String, runRoot: (String) -> String): String {
        runRoot("settings put global window_animation_scale $scale && settings put global transition_animation_scale $scale && settings put global animator_duration_scale $scale")
        return "Animation scales set to ${scale}x"
    }

    // 3. Termux Repo Builder & Git Sync
    fun buildTermuxRepo(repoFolder: String, runRoot: (String) -> String): String {
        val dir = "/data/data/com.termux/files/home/$repoFolder"
        val check = runRoot("[ -d \"$dir\" ] && echo OK").trim()
        if (check != "OK") return "Repo ~/$repoFolder not found"
        val cmd = "su -lp 10294 -c 'export PATH=/data/data/com.termux/files/usr/bin:\$PATH; cd \"$dir\" && ./gradlew assembleDebug 2>&1 | tail -n 8'"
        val out = runRoot(cmd)
        return out.ifBlank { "Build finished for ~/$repoFolder" }
    }

    fun gitPullRepo(repoFolder: String, runRoot: (String) -> String): String {
        val dir = "/data/data/com.termux/files/home/$repoFolder"
        val cmd = "su -lp 10294 -c 'export PATH=/data/data/com.termux/files/usr/bin:\$PATH; cd \"$dir\" && git pull --rebase 2>&1 && git status -s'"
        return runRoot(cmd).ifBlank { "Git up to date in ~/$repoFolder" }
    }

    // 4. Suite State Snapshot, Fresh-Install Wipe & Restore
    fun saveSuiteSnapshot(runRoot: (String) -> String): String {
        runRoot("mkdir -p /sdcard/UnboltSnapshots && tar -czf /sdcard/UnboltSnapshots/suite_latest.tar.gz /data/data/com.unbolt.home/shared_prefs /data/data/com.unbolt.home/databases /data/data/com.unbolt.hub/shared_prefs /data/data/com.unbolt.manager/shared_prefs /data/data/com.polyqon.xposed/shared_prefs 2>/dev/null")
        return "Saved snapshot -> /sdcard/UnboltSnapshots/suite_latest.tar.gz"
    }

    fun restoreSuiteSnapshot(runRoot: (String) -> String): String {
        if (!File("/sdcard/UnboltSnapshots/suite_latest.tar.gz").exists()) return "No snapshot found to restore"
        runRoot("tar -xzf /sdcard/UnboltSnapshots/suite_latest.tar.gz -C / 2>/dev/null && killall com.unbolt.home com.unbolt.hub com.unbolt.manager com.polyqon.xposed 2>/dev/null")
        return "Restored suite preferences & databases from snapshot"
    }

    fun wipeSuiteForOnboardingTest(runRoot: (String) -> String): String {
        listOf("com.unbolt.home", "com.unbolt.hub", "com.unbolt.manager", "com.polyqon.xposed").forEach {
            runRoot("pm clear $it >/dev/null 2>&1")
        }
        return "Cleared suite data (Fresh-install onboarding state active)"
    }

    // 5. Live .frro Color Token Hot-Test & SystemUI/Scope Reset
    fun testColorToken(hex: String, runRoot: (String) -> String): String {
        val clean = hex.trim().removePrefix("#")
        if (!clean.matches(Regex("^[0-9A-Fa-f]{6,8}$"))) return "Invalid hex color (use #RRGGBB)"
        runRoot("settings put secure unbolt_live_accent \"#$clean\" && mkdir -p /sdcard/PolyQon && echo \"accent=#$clean\" > /sdcard/PolyQon/live_token.prop")
        return "Staged live accent #$clean -> /sdcard/PolyQon/live_token.prop"
    }

    fun resetSystemUiAndScope(runRoot: (String) -> String): String {
        runRoot("rm -rf /data/user_de/0/com.android.systemui/cache/* /data/data/com.polyqon.xposed/cache/* 2>/dev/null && killall com.android.systemui")
        return "Cleared SystemUI & PolyQon caches + reloaded SystemUI"
    }

    // 6. Synthetic Unbolt Debug Crash / Trace Simulator
    fun triggerSyntheticDebugTrace(): String {
        // Debug-only surface: never inject test traces from a release build.
        if (!BuildConfig.DEBUG) return "Debug-only: synthetic trace is disabled in release builds"
        Log.e("UnboltDebugTest", "Synthetic test trace fired from Unbolt Builder Lab (com.polyqon.xposed / SystemUI hook check)")
        Log.w("polyqon", "UnboltDebugTest: Simulated token mismatch on One UI 7 QS panel")
        return "Injected synthetic trace into logcat! Open Unbolt Debug now to verify capture & redaction."
    }

    // 7. PolyQon Gradient Stop Normalizer & Dual-Path Ghost-Lock Sync
    fun fixPolyQonGradientStops(runRoot: (String) -> String): String {
        val d = '$'
        val cmd = """
            C=/data/local/tmp/polyqon-xposed.conf
            W=/data/local/tmp/polyqon-xposed.conf.working
            A=/data/adb/polyqon/polyqon-xposed.conf.working
            chattr -i "${d}C" 2>/dev/null || true
            [ ! -f "${d}C" ] && [ -f "${d}A" ] && cp "${d}A" "${d}C"
            [ ! -f "${d}C" ] && [ -f "${d}W" ] && cp "${d}W" "${d}C"
            [ ! -f "${d}C" ] && echo "NO_CONF_FOUND" && exit 0
            sed -i '/^clock_debug=/d; s/^ls_clock_color=.*/ls_clock_color=/' "${d}C" 2>/dev/null || true
            for k in clock_gradient_stops ls_clock_gradient_stops slider_gradient_stops; do
              if grep -q "^${d}{k}=" "${d}C"; then
                v=$(grep "^${d}{k}=" "${d}C" | cut -d= -f2- | tr ',' '-')
                sed -i "s|^${d}{k}=.*|${d}{k}=${d}{v}|" "${d}C"
              fi
            done
            chmod 644 "${d}C"
            chcon u:object_r:shell_data_file:s0 "${d}C" 2>/dev/null || true
            cp "${d}C" "${d}W" && chmod 644 "${d}W"
            if [ -d /data/adb/polyqon ]; then
              cp "${d}C" "${d}A" && cp "${d}C" /data/adb/polyqon/polyqon-xposed.conf
              chmod 644 "${d}A" /data/adb/polyqon/polyqon-xposed.conf
            fi
            touch "${d}C" && chattr +i "${d}C" 2>/dev/null || true
            echo "PolyQon stops normalized (, -> -), synced & locked"
        """.trimIndent()
        return runRoot(cmd).trim().ifBlank { "PolyQon config synced & locked" }
    }

    fun enablePolyQonAndRespawn(runRoot: (String) -> String): String {
        val d = '$'
        val out = runRoot("""
            for o in com.android.shell:PolyQonSystem com.android.shell:PolyQonGradient com.android.shell:PolyQonSystemUI; do
              cmd overlay enable "${d}o" 2>/dev/null || true
            done
            pkill -f com.android.systemui 2>/dev/null || true
            echo "Overlays enabled & SystemUI respawned"
        """.trimIndent()).trim()
        return out.ifBlank { "Overlays enabled & SystemUI respawned" }
    }

    fun probePolyQonStops(runRoot: (String) -> String): String {
        val d = '$'
        return runRoot("""
            echo "SDK ${d}(getprop ro.build.version.sdk) | OneUI ${d}(getprop ro.build.version.sem) | ${d}(getenforce)"
            grep -E 'gradient_stops=|ls_clock_color=' /data/local/tmp/polyqon-xposed.conf 2>/dev/null || echo "No stops found"
        """.trimIndent()).trim()
    }

}
