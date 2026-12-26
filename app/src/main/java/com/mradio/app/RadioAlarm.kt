package com.mradio.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** The alarm that will ring next. */
internal data class ScheduledAlarm(
    val at: Long, val stationId: String, val hour: Int, val minute: Int, val repeat: AlarmRepeat,
)

/**
 * Radio wake-up alarm, once or repeating. AlarmClockInfo exposes the upcoming alarm to Android and
 * requires exact-alarm access on devices that enforce the special permission.
 */
internal object RadioAlarm {
    private const val PREFS = "mradio_alarm"
    const val ACTION_PLAY_ALARM = "com.mradio.app.PLAY_RADIO_ALARM"
    private const val REQUEST_CODE = 9301
    private val _alarm = MutableStateFlow<ScheduledAlarm?>(null)
    val alarm: StateFlow<ScheduledAlarm?> = _alarm

    private fun store(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_CODE,
            Intent(context, RadioAlarmReceiver::class.java).setAction(ACTION_PLAY_ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Alarms saved by older versions have no hour, minute or repeat; take them from the time. */
    private fun saved(context: Context): ScheduledAlarm? {
        val store = store(context)
        val at = store.getLong("at", 0L)
        val station = store.getString("station", null)
        if (at <= 0L || station.isNullOrBlank()) return null
        val local = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
        return ScheduledAlarm(
            at, station, store.getInt("hour", local.hour), store.getInt("minute", local.minute),
            AlarmRepeat.fromSaved(store.getString("repeat", null)),
        )
    }

    private fun save(context: Context, alarm: ScheduledAlarm?) {
        val edit = store(context).edit().clear()
        if (alarm != null) {
            edit.putLong("at", alarm.at).putString("station", alarm.stationId)
                .putInt("hour", alarm.hour).putInt("minute", alarm.minute)
                .putString("repeat", alarm.repeat.name)
        }
        edit.apply()
        _alarm.value = alarm
    }

    fun init(context: Context) {
        _alarm.value = saved(context)?.takeIf {
            it.repeat != AlarmRepeat.ONCE || it.at > System.currentTimeMillis()
        }
    }

    /** Registers the alarm again after a restart, app update, new time zone or alarm permission. */
    fun restoreScheduled(context: Context) {
        val alarm = saved(context) ?: return save(context, null)
        val at = AlarmSchedule.restored(alarm.at, alarm.hour, alarm.minute, alarm.repeat, ZonedDateTime.now())
            ?: return save(context, null)
        register(context, alarm.copy(at = at.toInstant().toEpochMilli()))
    }

    /** Keeps the alarm saved even without permission, so granting it later restores the alarm. */
    private fun register(context: Context, alarm: ScheduledAlarm) {
        save(context, alarm)
        if (!canSchedule(context)) {
            Library.logPlayback("Radio alarm needs exact-alarm permission")
            return
        }
        runCatching { setAlarmClock(context, alarm.at) }
            .onFailure { Library.logPlayback("Radio alarm reschedule failed: ${it.javaClass.simpleName}") }
    }

    private fun setAlarmClock(context: Context, atMillis: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getActivity(
            context, REQUEST_CODE,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), pending(context))
    }

    fun canSchedule(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return manager.canScheduleExactAlarms()
    }

    fun requestPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .setData(Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun schedule(context: Context, hour: Int, minute: Int, stationId: String, repeat: AlarmRepeat) {
        require(Library.stations.value.any { it.id == stationId && it.streams.isNotEmpty() }) {
            "Choose a saved station with a stream URL"
        }
        check(canSchedule(context)) { "Allow exact alarms in Android settings first" }
        val at = AlarmSchedule.next(hour, minute, repeat, ZonedDateTime.now()).toInstant().toEpochMilli()
        setAlarmClock(context, at)
        save(context, ScheduledAlarm(at, stationId, hour, minute, repeat))
    }

    fun cancel(context: Context) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(context))
        save(context, null)
    }

    /** Called when the alarm rings: returns its station and sets the next one if it repeats. */
    fun consume(context: Context): String? {
        val alarm = saved(context) ?: return null
        if (alarm.repeat == AlarmRepeat.ONCE) save(context, null)
        else restoreScheduled(context)
        return alarm.stationId
    }
}

/** Explicit, non-exported alarm broadcast. No arbitrary URLs or station IDs accepted from intents. */
class RadioAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RadioAlarm.ACTION_PLAY_ALARM) return
        Library.init(context)
        val station = RadioAlarm.consume(context)
        if (station == null) {
            Library.logPlayback("Radio alarm fired without a saved station")
            return
        }
        // A station that no longer exists still wakes the listener: the service plays the alarm sound.
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, PlaybackService::class.java)
                    .setAction(RadioAlarm.ACTION_PLAY_ALARM)
                    .putExtra("stationId", station),
            )
        }.onFailure {
            Library.logPlayback("Alarm couldn't start playback: ${it.javaClass.simpleName}")
        }
    }
}

/** Restores the alarm after boot, an app update, a time-zone change or newly granted alarm access. */
class RadioAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                Library.init(context)
                RadioAlarm.restoreScheduled(context)
            }
        }
    }
}
