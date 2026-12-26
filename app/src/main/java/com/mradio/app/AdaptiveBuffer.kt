package com.mradio.app

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import kotlin.math.pow

/**
 * Learns how steady the connection is. Every interruption raises a score that halves each ten
 * minutes; a higher score makes the player collect more sound before it starts again. A good
 * connection keeps the fast start, a weak one gets one longer wait instead of repeated gaps.
 */
internal class AdaptiveBuffer(private val nowMs: () -> Long) {
    private var score = 0.0
    private var updatedAt = nowMs()

    @Synchronized
    fun onInterrupted() {
        score = current() + 1.0
        updatedAt = nowMs()
    }

    /** A different network says nothing about the previous one. */
    @Synchronized
    fun onNetworkChanged() {
        score = 0.0
        updatedAt = nowMs()
    }

    /** Sound to collect before playback starts or resumes; zero keeps the player's own value. */
    @Synchronized
    fun requiredMs(): Long = when {
        current() < 1.5 -> 0L
        current() < 3.5 -> 6_000L
        else -> 10_000L
    }

    private fun current(): Double =
        score * 0.5.pow((nowMs() - updatedAt).coerceAtLeast(0L) / HALF_LIFE_MS)

    private companion object {
        const val HALF_LIFE_MS = 10 * 60_000.0
    }
}

@OptIn(UnstableApi::class)
internal class AdaptiveLoadControl(private val buffer: AdaptiveBuffer) : DefaultLoadControl() {
    // Stations send at most a few seconds ahead, so waiting has a limit even on a bad connection.
    private var waitingSince = 0L

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (!super.shouldStartPlayback(parameters)) return false
        val now = android.os.SystemClock.elapsedRealtime()
        val required = buffer.requiredMs()
        if (parameters.bufferedDurationUs / 1000 >= required) {
            waitingSince = 0L
            return true
        }
        if (waitingSince == 0L) waitingSince = now
        val waitedLongEnough = now - waitingSince >= required
        if (waitedLongEnough) waitingSince = 0L
        return waitedLongEnough
    }
}

/** A radio paused for a while continues live, not with the sound that was buffered back then. */
internal object LiveResume {
    const val AFTER_MS = 30_000L
    fun shouldRejoin(pausedForMs: Long?, transient: Boolean): Boolean =
        !transient && pausedForMs != null && pausedForMs >= AFTER_MS
}
