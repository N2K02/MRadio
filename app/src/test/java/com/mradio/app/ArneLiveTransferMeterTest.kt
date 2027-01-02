package com.mradio.app

import org.junit.Assert.*
import org.junit.Test

class ArneLiveTransferMeterTest {
    @Test fun defaultRouteWindowIsMeasuredWithoutPolling() {
        var now = 0L
        val reports = mutableListOf<TransferWindow>()
        val meter = LiveTransferMeter({ now }, reports::add)
        meter.onRoute(DefaultRoute.WIFI)
        meter.start()
        meter.bytes(5000)
        now = 5_000
        meter.onRoute(DefaultRoute.MOBILE)
        meter.bytes(4000)
        assertTrue(reports.isEmpty())
        now = 15_000
        meter.onRoute(DefaultRoute.OTHER)
        meter.bytes(1000)
        assertEquals(TransferWindow(15_000,5000,4000,1000,0,1), reports.single())
        assertTrue(reports.single().diagnostic().contains("system_default_route_estimate"))
        meter.end()
        meter.close()
        now += 30_000
        meter.start()
        meter.bytes(123)
        assertEquals(1, reports.size)
    }
    @Test fun staleIdleWindowCannotPolluteNextStream() {
        var now = 0L
        val reports = mutableListOf<TransferWindow>()
        val meter = LiveTransferMeter({ now }, reports::add)
        meter.onRoute(DefaultRoute.WIFI)
        meter.start()
        meter.bytes(100_000)
        meter.end()
        now = 30_000
        meter.start()
        meter.bytes(100)
        now += 15_000
        meter.bytes(200)
        assertEquals(300L, reports.single().wifiBytes)
    }
    @Test fun negativeAndPostEndBytesIgnored() {
        var now = 0L
        val reports = mutableListOf<TransferWindow>()
        val meter = LiveTransferMeter({ now }, reports::add)
        meter.bytes(420)
        meter.end()
        meter.start()
        meter.bytes(-1)
        now += 15_000
        meter.bytes(15)
        assertEquals(15L, reports.single().unknownBytes)
        assertEquals(1, reports.single().activeTransfers)
        meter.end()
        meter.bytes(999)
    }
    @Test fun bufferCacheDecayAndReset() {
        var now = 0L
        val adapter = AdaptiveBuffer { now }
        repeat(4) { adapter.onInterrupted() }
        val d = adapter.currentDecision()
        assertEquals(10_000L, d.bufferMs)
        val next = requireNotNull(d.nextCheckMs)
        now = next - 1
        assertEquals(10_000L, adapter.requiredMs())
        now = next
        assertEquals(6_000L, adapter.requiredMs())
        now = 1_800_000
        assertEquals(0L, adapter.requiredMs())
        repeat(4) { adapter.onInterrupted() }
        adapter.onNetworkChanged()
        assertEquals(0L, adapter.requiredMs())
    }
}
