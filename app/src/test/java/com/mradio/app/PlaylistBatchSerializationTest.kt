package com.mradio.app

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

/** Same Station.toJson() as production, made-up entries; no preference I/O in timing. */
class PlaylistBatchSerializationTest {
    private fun snapshot(stations: List<Station>, favorites: List<String>): Pair<String, String> =
        JSONArray().apply { stations.forEach { put(it.toJson()) } }.toString() to JSONArray(favorites).toString()

    @Test fun sameFinalSnapshotWithLinearSerialization() {
        val input = (1..500).map {
            Station("custom:fixture-$it", "Synthetic station $it",
                listOf("https://example.test/radio/$it"), country = "MU")
        }
        val initialFavorites = listOf("mu:topfm")
        snapshot(input.take(20), initialFavorites) // initialize JSON implementation before timing
        val stations = mutableListOf<Station>()
        val favorites = initialFavorites.toMutableList()
        var previousSnapshot = "" to ""
        var previousChars = 0L
        val oldStart = System.nanoTime()
        input.forEach {
            stations += it
            favorites += it.id
            previousSnapshot = snapshot(stations, favorites)
            previousChars += previousSnapshot.first.length + previousSnapshot.second.length
        }
        val elapsedOld = System.nanoTime() - oldStart
        val newStart = System.nanoTime()
        val next = snapshot(input, initialFavorites + input.map { it.id })
        val elapsedNew = System.nanoTime() - newStart
        val nextChars = next.first.length + next.second.length
        assertEquals(previousSnapshot, next)
        assertTrue(previousChars > 100L * nextChars)
        println("Synthetic 500-station JSON serialization: old 1000 key writes, $previousChars chars, ${elapsedOld / 1_000_000.0} ms; batch 2 keys/1 editor, $nextChars chars, ${elapsedNew / 1_000_000.0} ms. No disk or Android battery claim.")
    }
}
