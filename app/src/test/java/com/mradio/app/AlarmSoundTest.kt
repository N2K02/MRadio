package com.mradio.app

import android.media.AudioDeviceInfo
import android.media.AudioManager
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSoundTest {
    private fun source(name: String) = listOf(File("src/main/java/com/mradio/app/$name"),
        File("app/src/main/java/com/mradio/app/$name")).first { it.isFile }.readText()

    @Test fun aRefusedSoundRequestNeverSilencesTheAlarm() {
        assertEquals(AlarmReaction.FULL, AlarmRules.whenAsking(inCall = false))
        assertEquals(AlarmReaction.QUIET, AlarmRules.whenAsking(inCall = true))
        assertTrue("Quiet is still audible", AlarmRules.QUIET_VOLUME in 0.05f..0.5f)
    }

    /** Otherwise an alarm that began during a call would stay quiet after it. */
    @Test fun everyRequestIsAnsweredInTheEnd() {
        for (inCall in listOf(true, false)) {
            assertTrue(AlarmRules.askAgain(AudioManager.AUDIOFOCUS_REQUEST_FAILED, inCall))
            assertFalse("Answered by itself", AlarmRules.askAgain(AudioManager.AUDIOFOCUS_REQUEST_DELAYED, inCall))
        }
        assertTrue("An internet call", AlarmRules.askAgain(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, inCall = true))
        assertFalse(AlarmRules.askAgain(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, inCall = false))
        assertEquals(AlarmReaction.FULL, AlarmRules.onFocusChange(AudioManager.AUDIOFOCUS_GAIN, 0))
    }

    @Test fun aCallOrAnAssistantMakesItQuietForAWhile() {
        assertEquals(AlarmReaction.QUIET, AlarmRules.onFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, 1_000))
        assertEquals(AlarmReaction.QUIET, AlarmRules.onFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK, 1_000_000))
        assertTrue(AlarmRules.inCall(AudioManager.MODE_IN_CALL))
        assertTrue(AlarmRules.inCall(AudioManager.MODE_RINGTONE))
        assertFalse(AlarmRules.inCall(AudioManager.MODE_NORMAL))
    }

    @Test fun anotherAppStopsItOnlyOnceTheListenerCanBeUp() {
        assertEquals(AlarmReaction.KEEP, AlarmRules.onFocusChange(AudioManager.AUDIOFOCUS_LOSS, 0))
        assertEquals(AlarmReaction.KEEP, AlarmRules.onFocusChange(AudioManager.AUDIOFOCUS_LOSS, AlarmRules.INSIST_MS - 1))
        assertEquals(AlarmReaction.STOP, AlarmRules.onFocusChange(AudioManager.AUDIOFOCUS_LOSS, AlarmRules.INSIST_MS))
    }

    @Test fun earphonesTakeOverOnlyLater() {
        assertTrue(AlarmRules.meansAwake(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AlarmRules.INSIST_MS))
        assertFalse(AlarmRules.meansAwake(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 1_000))
        assertFalse(AlarmRules.meansAwake(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AlarmRules.INSIST_MS))
    }

    @Test fun theAlarmUsesItsOwnChannelAndTheRadioGetsItsOwnBack() {
        val service = source("PlaybackService.kt")
        val alarm = service.substringAfter("private fun startAlarm(").substringBefore("override fun onGetSession(")
        assertTrue("Before anything is played", alarm.indexOf("alarmSound.start()") in 1 until alarm.indexOf("player.setMediaItem("))
        assertEquals("Neither the station nor the alarm sound ends it", 2, alarm.split("alarm = true)").size - 1)
        assertTrue(alarm.indexOf("setSleepTimer(0)") in 1 until alarm.indexOf("alarmSound.start()"))
        assertTrue(service.contains("if (!alarm) alarmSound.end()"))
        assertTrue(service.contains("if (!playWhenReady) alarmSound.end()"))
        assertTrue(service.contains("player.setHandleAudioBecomingNoisy(!alarm)"))
        assertFalse(source("VolumeUi.kt").contains("getStreamVolume(AudioManager.STREAM_MUSIC)"))
        assertTrue(source("RadioSettings.kt").contains("alarm volume, even when media is muted"))
    }
}
