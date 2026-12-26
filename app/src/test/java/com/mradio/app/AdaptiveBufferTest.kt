package com.mradio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveBufferTest {
    private var now = 0L
    private val buffer = AdaptiveBuffer { now }

    @Test fun aSteadyConnectionKeepsTheFastStart() {
        assertEquals(0L, buffer.requiredMs())
        buffer.onInterrupted()
        assertEquals(0L, buffer.requiredMs())
    }

    @Test fun repeatedInterruptionsCollectMoreSoundThenRecover() {
        repeat(2) { buffer.onInterrupted() }
        assertEquals(6_000L, buffer.requiredMs())
        repeat(2) { buffer.onInterrupted() }
        assertEquals(10_000L, buffer.requiredMs())
        now += 30 * 60_000L
        assertEquals(0L, buffer.requiredMs())
    }

    @Test fun anotherNetworkStartsFresh() {
        repeat(4) { buffer.onInterrupted() }
        buffer.onNetworkChanged()
        assertEquals(0L, buffer.requiredMs())
    }

    @Test fun onlyALongPauseRejoinsLive() {
        assertTrue(LiveResume.shouldRejoin(30_000L, transient = false))
        assertFalse(LiveResume.shouldRejoin(5_000L, transient = false))
        assertFalse(LiveResume.shouldRejoin(null, transient = false))
        assertFalse(LiveResume.shouldRejoin(60_000L, transient = true))
    }
}
