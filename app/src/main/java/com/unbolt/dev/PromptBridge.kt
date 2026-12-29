package com.unbolt.dev

import java.net.InetSocketAddress
import java.net.Socket

/**
 * Bridge to the optional local prompt service on the device's own loopback
 * (default port 4096). Probing fails fast and plainly: a missing service is a
 * normal state, not a crash, so every failure is caught here and reported as a
 * short message.
 */
object PromptBridge {
    const val HOST = "127.0.0.1"
    const val DEFAULT_PORT = 4096

    /** Short enough that the tab never waits on a dead agent. */
    const val PROBE_TIMEOUT_MS = 700

    const val NOT_RUNNING = "No local Prompt agent is running"

    /** True when something accepts a TCP connection on the agent port. Never throws. */
    fun isRunning(port: Int = DEFAULT_PORT, timeoutMs: Int = PROBE_TIMEOUT_MS): Boolean =
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(HOST, port), timeoutMs)
                socket.soTimeout = timeoutMs
                true
            }
        }.getOrDefault(false)

    /** One plain line for the UI: no stack trace, no exception text. */
    fun statusLine(port: Int = DEFAULT_PORT): String =
        if (isRunning(port)) "Local Prompt agent · $HOST:$port" else NOT_RUNNING
}
