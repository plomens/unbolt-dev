package com.unbolt.dev

import android.os.Build

object Fold6NodeCompat {
    data class NodeState(
        val badgeText: String,
        val oneUiLabel: String,
        val isTempRoot: Boolean,
        val isOneUi85Plus: Boolean
    )

    fun inspect(runRoot: (String) -> String): NodeState {
        val sep = runRoot("getprop ro.build.version.sep 2>/dev/null").trim().toIntOrNull() ?: 0
        val oneUi = when {
            sep >= 170500 -> "One UI 8.5+"
            sep >= 160000 -> "One UI 7.0"
            sep >= 150000 -> "One UI 6.x"
            Build.VERSION.SDK_INT >= 36 -> "One UI 8.5+"
            Build.VERSION.SDK_INT == 35 -> "One UI 7.0"
            else -> "Android ${Build.VERSION.RELEASE}"
        }
        val uidZero = runRoot("id -u 2>/dev/null").trim() == "0"
        val persistentAdb = runRoot("[ -d /data/adb/modules ] && echo yes || echo no").trim() == "yes"
        val isTemp = uidZero && !persistentAdb
        val mode = when {
            isTemp -> "TEMP-ROOT"
            uidZero -> "FULL-ROOT"
            else -> "USER"
        }
        val tag = if (Build.MODEL.contains("F956", true)) "FOLD6 • $oneUi • $mode" else "$oneUi • $mode"
        return NodeState(
            badgeText = tag,
            oneUiLabel = oneUi,
            isTempRoot = isTemp,
            isOneUi85Plus = sep >= 170500 || Build.VERSION.SDK_INT >= 36
        )
    }
}
