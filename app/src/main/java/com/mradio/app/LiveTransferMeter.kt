package com.mradio.app

/** Logical media transfers, not actual sockets. Attribution is to the
 * system's current default route, which can be different from a live socket's route. */
internal enum class DefaultRoute { WIFI, MOBILE, OTHER, UNKNOWN }

internal data class TransferWindow(
    val elapsedMs: Long, val wifiBytes: Long, val mobileBytes: Long,
    val otherBytes: Long, val unknownBytes: Long, val activeTransfers: Int,
) {
    private fun rate(bytes: Long): Long {
        if (elapsedMs <= 0) return 0L
        // Divide as Double to avoid overflow; clamp extreme inputs.
        return (bytes.toDouble() * 8_000.0 / elapsedMs).toLong().coerceAtLeast(0L)
    }
    fun diagnostic(): String =
        "windowMs=$elapsedMs wifiBytes=$wifiBytes mobileBytes=$mobileBytes otherBytes=$otherBytes " +
        "unknownBytes=$unknownBytes wifiBpsEstimate=${rate(wifiBytes)} mobileBpsEstimate=${rate(mobileBytes)} " +
        "otherBpsEstimate=${rate(otherBytes)} unknownBpsEstimate=${rate(unknownBytes)} activeMediaTransfers=$activeTransfers " +
        "attribution=system_default_route_estimate"
}

/** Reports at most once per 15 s during actual transfers; no extra timers,
 * polling or network traffic. Callbacks from multiple loader threads are safe. */
internal class LiveTransferMeter(
    private val clock: () -> Long,
    private val emit: (TransferWindow) -> Unit,
) {
    private var route = DefaultRoute.UNKNOWN
    private val bytes = LongArray(DefaultRoute.entries.size)
    private var active = 0
    private var windowStart: Long? = null
    private var idleAt: Long? = null
    private var closed = false

    @Synchronized
    fun onRoute(value: DefaultRoute) { if (!closed) route = value }

    @Synchronized
    fun start() {
        if (closed) return
        val now = clock().coerceAtLeast(0L)
        if (active == 0 && idleAt?.let { now - it >= 15_000L } == true) {
            bytes.fill(0L)
            windowStart = now
        }
        active = (active + 1).coerceAtMost(1024)
        idleAt = null
        if (windowStart == null) windowStart = now
    }

    fun bytes(count: Int) {
        val report = synchronized(this) {
            if (closed || active == 0 || count <= 0) return
            val n = route.ordinal
            bytes[n] = bytes[n].coerceAtMost(Long.MAX_VALUE - count.toLong()) + count
            reportIfDue()
        }
        report?.let(emit)
    }

    fun end() {
        val report = synchronized(this) {
            if (closed || active == 0) return
            active--
            if (active == 0) idleAt = clock().coerceAtLeast(0L)
            reportIfDue()
        }
        report?.let(emit)
    }

    private fun reportIfDue(): TransferWindow? {
        val now = clock().coerceAtLeast(0L)
        val start = windowStart ?: now.also { windowStart = it }
        val span = (now - start).coerceAtLeast(0L)
        if (span < 15_000L) return null
        val report = TransferWindow(span, bytes[0], bytes[1], bytes[2], bytes[3], active)
        bytes.fill(0L)
        windowStart = now
        return report
    }

    @Synchronized
    fun close() {
        closed = true
        active = 0
        bytes.fill(0L)
        windowStart = null
        idleAt = null
    }
}
