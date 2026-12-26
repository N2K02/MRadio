package com.mradio.app

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmScheduleTest {
    private val zone = ZoneId.of("Indian/Mauritius")
    // 2026-12-25 is a Friday.
    private fun at(day: Int, hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone)

    @Test fun onceRingsLaterTodayOrTomorrow() {
        assertEquals(at(25, 7), AlarmSchedule.next(7, 0, AlarmRepeat.ONCE, at(25, 6)))
        assertEquals(at(26, 7), AlarmSchedule.next(7, 0, AlarmRepeat.ONCE, at(25, 7)))
        assertEquals(at(26, 7), AlarmSchedule.next(7, 0, AlarmRepeat.DAILY, at(25, 22)))
    }

    @Test fun weekdaysSkipTheWeekend() {
        assertEquals(at(25, 7), AlarmSchedule.next(7, 0, AlarmRepeat.WEEKDAYS, at(25, 6)))
        assertEquals(at(28, 7), AlarmSchedule.next(7, 0, AlarmRepeat.WEEKDAYS, at(25, 7)))
        assertEquals(at(28, 7), AlarmSchedule.next(7, 0, AlarmRepeat.WEEKDAYS, at(27, 23, 59)))
    }

    @Test fun aSkippedClockHourStillRings() {
        val paris = ZoneId.of("Europe/Paris")
        val now = ZonedDateTime.of(2027, 3, 28, 0, 0, 0, 0, paris)
        assertEquals(28, AlarmSchedule.next(2, 30, AlarmRepeat.DAILY, now).dayOfMonth)
    }

    @Test fun restoringDropsOnlyAPassedOneTimeAlarm() {
        val passed = at(25, 7).toInstant().toEpochMilli()
        assertNull(AlarmSchedule.restored(passed, 7, 0, AlarmRepeat.ONCE, at(25, 9)))
        assertEquals(at(26, 7), AlarmSchedule.restored(passed, 7, 0, AlarmRepeat.DAILY, at(25, 9)))
        assertEquals(at(25, 7), AlarmSchedule.restored(passed, 7, 0, AlarmRepeat.ONCE, at(25, 6)))
    }

    @Test fun unknownSavedRepeatMeansOnce() {
        assertEquals(AlarmRepeat.ONCE, AlarmRepeat.fromSaved(null))
        assertEquals(AlarmRepeat.ONCE, AlarmRepeat.fromSaved("MONTHLY"))
        assertEquals(AlarmRepeat.WEEKDAYS, AlarmRepeat.fromSaved("WEEKDAYS"))
    }

    @Test fun thereIsAlwaysASoundToPlay() {
        assertEquals(listOf("own"), AlarmFallback.tones(listOf(null, ""), "own"))
        assertEquals(listOf("alarm", "own"), AlarmFallback.tones(listOf("alarm", "alarm"), "own"))
    }

    @Test fun alarmSoundPlaysOnlyWhenTheStationStaysSilent() {
        assertTrue(AlarmFallback.needed(stationUnchanged = true, playWhenReady = true, ready = false))
        assertFalse(AlarmFallback.needed(stationUnchanged = true, playWhenReady = true, ready = true))
        assertFalse(AlarmFallback.needed(stationUnchanged = true, playWhenReady = false, ready = false))
        assertFalse(AlarmFallback.needed(stationUnchanged = false, playWhenReady = true, ready = false))
    }
}
