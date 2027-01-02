package com.mradio.app

import dev.n2k02.networkcore.LiveBufferDecision
import dev.n2k02.networkcore.LiveRecoveryPolicy

/**
 * ARNE live-buffer decisions are evaluated only at interruption events, route
 * changes or their calculated decay deadline. Media3's repeated buffer polls
 * merely read the cached decision. All media loading remains platform-owned.
 */
internal class AdaptiveBuffer(private val nowMs: () -> Long) {
    private var decision = LiveRecoveryPolicy.buffer(0.0, 0L, false)
    private var updatedAt = nowMs().coerceAtLeast(0L)

    private fun elapsed(now: Long): Long = (now - updatedAt).coerceAtLeast(0L)

    @Synchronized
    fun onInterrupted(): LiveBufferDecision {
        val now = nowMs().coerceAtLeast(0L)
        decision = LiveRecoveryPolicy.buffer(decision.score, elapsed(now), true)
        updatedAt = now
        return decision
    }

    /** Same transport with a replacement default Network also starts fresh. */
    @Synchronized
    fun onNetworkChanged(): LiveBufferDecision {
        decision = LiveRecoveryPolicy.buffer(0.0, 0L, false)
        updatedAt = nowMs().coerceAtLeast(0L)
        return decision
    }

    @Synchronized
    fun currentDecision(): LiveBufferDecision {
        val now = nowMs().coerceAtLeast(0L)
        val deadline = decision.nextCheckMs
        if (deadline != null && elapsed(now) >= deadline) {
            decision = LiveRecoveryPolicy.buffer(decision.score, elapsed(now), false)
            updatedAt = now
        }
        return decision
    }

    @Synchronized
    fun requiredMs(): Long = currentDecision().bufferMs
}
