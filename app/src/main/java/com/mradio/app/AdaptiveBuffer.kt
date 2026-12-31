package com.mradio.app

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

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
