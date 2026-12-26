package com.mradio.app

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningHabitsTest {
    // 2026-12-21 is a Monday.
    private val monday = LocalDateTime.of(2026, 12, 21, 7, 0)
    private val all = setOf("news", "music")

    private fun ListeningHabits.listen(id: String, start: LocalDateTime, minutes: Int) =
        repeat(minutes) { learn(id, 60_000L, start.plusMinutes(it.toLong())) }

    @Test fun learnsTheStationForEachTimeOfDay() {
        val habits = ListeningHabits()
        for (day in 0L..4L) {
            habits.listen("news", monday.plusDays(day), 30)
            habits.listen("music", monday.plusDays(day).withHour(18), 45)
        }
        assertEquals("news", habits.predict(monday.plusDays(7), all)?.stationId)
        assertEquals("news", habits.predict(monday.plusDays(7).withHour(6), all)?.stationId)
        assertEquals("music", habits.predict(monday.plusDays(7).withHour(18), all)?.stationId)
        assertNull(habits.predict(monday.plusDays(7).withHour(12), all))
    }

    @Test fun staysSilentWithoutEnoughEvidenceOrAClearFavourite() {
        val habits = ListeningHabits()
        habits.listen("news", monday, 5)
        assertNull(habits.predict(monday, all))
        val split = ListeningHabits()
        listOf("a", "b", "c").forEach { split.listen(it, monday, 30) }
        assertNull(split.predict(monday, setOf("a", "b", "c")))
    }

    @Test fun followsANewHabitAndForgetsTheOldOne() {
        val habits = ListeningHabits()
        for (day in 0L..4L) habits.listen("news", monday.plusDays(day), 30)
        for (day in 28L..32L) habits.listen("music", monday.plusDays(day), 30)
        assertEquals("music", habits.predict(monday.plusDays(35), all)?.stationId)
        habits.listen("other", monday.plusYears(1), 1)
        assertNull(habits.predict(monday.plusYears(1), all))
    }

    @Test fun suggestsOnlyAvailableStations() {
        val habits = ListeningHabits()
        habits.listen("news", monday, 40)
        assertNotNull(habits.predict(monday, setOf("news")))
        assertNull(habits.predict(monday, setOf("music")))
    }

    @Test fun savesAndRestoresTheModel() {
        val habits = ListeningHabits()
        habits.listen("news", monday, 40)
        val restored = ListeningHabits.fromJson(habits.toJson())
        assertEquals("news", restored.predict(monday, all)?.stationId)
        listOf(null, "", "{}", """{"day":1,"stations":{"x":[1]}}""", """{"day":1,"stations":{"x":[-1]}}""").forEach {
            assertNull(ListeningHabits.fromJson(it).predict(monday, setOf("x")))
        }
    }

    @Test fun ignoresImpossibleDurationsAndKeepsAFixedSize() {
        val habits = ListeningHabits()
        habits.learn("news", 24 * 3_600_000L, monday)
        habits.learn("news", -5L, monday)
        assertNull(habits.predict(monday, all))
        repeat(60) { habits.listen("s$it", monday, it + 1) }
        assertTrue(org.json.JSONObject(habits.toJson()).getJSONObject("stations").length() <= 40)
    }

    @Test fun autoPlayContinuesARecentStationAndOtherwiseFollowsTheHabit() {
        assertEquals("last", AutoPlayChoice.choose("last", 10 * 60_000L, "usual"))
        assertEquals("usual", AutoPlayChoice.choose("last", 5 * 3_600_000L, "usual"))
        assertEquals("usual", AutoPlayChoice.choose("last", null, "usual"))
        assertEquals("last", AutoPlayChoice.choose("last", 5 * 3_600_000L, null))
        assertNull(AutoPlayChoice.choose(null, null, null))
    }
}
