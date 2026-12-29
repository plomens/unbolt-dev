package com.unbolt.dev

data class DiagnosticReport(
    val selinux: String = "Enforcing",
    val overlays: String = "",
    val crashes: String = "",
    val kernel: String = ""
)

object DevDiagnostics {
    fun fetchBatchedDiagnostics(runRoot: (String) -> String): DiagnosticReport {
        val raw = runRoot(
            "echo '===SELINUX==='; getenforce 2>/dev/null; " +
            "echo '===OVERLAYS==='; cmd overlay list 2>/dev/null | grep -iE 'polyqon|unbolt' | head -n 20; " +
            "echo '===CRASHES==='; logcat -d -t 80 2>/dev/null | grep -iE 'FATAL|AndroidRuntime|unbolt|polyqon' | tail -n 25; " +
            "echo '===KERNEL==='; uname -r 2>/dev/null"
        )
        fun section(tag: String): String =
            raw.substringAfter("=== $tag ===", raw.substringAfter("===$tag===", ""))
                .substringBefore("===").trim()

        return DiagnosticReport(
            selinux = section("SELINUX").ifBlank { "Unknown" },
            overlays = section("OVERLAYS"),
            crashes = section("CRASHES"),
            kernel = section("KERNEL")
        )
    }
}
