package com.mradio.app

import java.time.DayOfWeek
import java.time.ZonedDateTime

/** How often the radio alarm rings. */
internal enum class AlarmRepeat(val label: String) {
    ONCE("Once"),
    WEEKDAYS("Weekdays"),
    DAILY("Every day");

    companion object {
        fun fromSaved(value: String?): AlarmRepeat = entries.firstOrNull { it.name == value } ?: ONCE
    }
}

/** Pure date arithmetic for the radio alarm, in the phone's current time zone. */
internal object AlarmSchedule {
    /** The first matching time strictly after [now]. */
    fun next(hour: Int, minute: Int, repeat: AlarmRepeat, now: ZonedDateTime): ZonedDateTime {
        require(hour in 0..23 && minute in 0..59) { "Invalid alarm time" }
        var day = now.toLocalDate()
        while (true) {
            val candidate = day.atTime(hour, minute).atZone(now.zone)
            val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
            if (candidate.isAfter(now) && !(repeat == AlarmRepeat.WEEKDAYS && weekend)) return candidate
            day = day.plusDays(1)
        }
    }

    /** After a restart, update or time-zone change. A one-time alarm that already passed is gone. */
    fun restored(
        savedAtMillis: Long, hour: Int, minute: Int, repeat: AlarmRepeat, now: ZonedDateTime,
    ): ZonedDateTime? =
        if (repeat == AlarmRepeat.ONCE && savedAtMillis <= now.toInstant().toEpochMilli()) null
        else next(hour, minute, repeat, now)
}

/** The alarm must wake the listener even when its station cannot be reached. */
internal object AlarmFallback {
    const val WAIT_MS = 40_000L

    /** True when the alarm's station is still wanted but has not produced sound yet. */
    fun needed(stationUnchanged: Boolean, playWhenReady: Boolean, ready: Boolean): Boolean =
        stationUnchanged && playWhenReady && !ready

    /**
     * The sounds to try, in order. A phone can have no alarm sound set, or one that is on a
     * removed card, so mRadio's own sound always comes last.
     */
    fun tones(phoneTones: List<String?>, ownTone: String): List<String> =
        (phoneTones.filterNotNull().filter { it.isNotBlank() } + ownTone).distinct()
}
