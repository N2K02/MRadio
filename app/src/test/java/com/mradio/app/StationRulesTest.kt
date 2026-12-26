package com.mradio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StationRulesTest {
    private fun station(id: String, name: String = id, streams: List<String> = listOf("https://example.org/$id"), slug: String? = null) =
        Station(id, name, streams, streemaSlug = slug)

    @Test fun transientItemsAreNotLibraryStations() {
        assertTrue(TransientStations.isTransient("external:https://example.org/live"))
        assertTrue(TransientStations.isTransient(TransientStations.ALARM_TONE))
        assertFalse(TransientStations.isAlarm("external:https://example.org/live"))
        assertFalse(TransientStations.isTransient("mu:topfm"))
        assertFalse(TransientStations.isTransient(null))
    }

    @Test fun backupAcceptsStreemaStationsWithoutALinkYet() {
        assertTrue(BackupRules.validStreams(station("st:Top_FM", streams = emptyList(), slug = "Top_FM")))
        assertFalse(BackupRules.validStreams(station("custom:1", streams = emptyList())))
        assertTrue(BackupRules.validStreams(station("a", streams = List(20) { "https://example.org/$it" })))
        assertFalse(BackupRules.validStreams(station("a", streams = listOf("file:///etc/hosts"))))
        assertFalse(BackupRules.validStreams(station("a", streams = List(61) { "https://example.org/$it" })))
    }

    @Test fun recentlyPlayedLeavesOutFavouritesHiddenAndPlaying() {
        val recent = listOf(
            station("playing"), station("favourite"), station("gone", "Gone FM"),
            station("one"), station("one"), station(TransientStations.ALARM_TONE), station("two"),
        )
        val shown = RecentStations.forHome(recent, listOf("favourite"), setOf("gonefm"), "playing")
        assertEquals(listOf("one", "two"), shown.map { it.id })
        assertEquals(RecentStations.LIMIT, RecentStations.forHome(List(20) { station("s$it") }, emptyList(), emptySet(), null).size)
    }
}
