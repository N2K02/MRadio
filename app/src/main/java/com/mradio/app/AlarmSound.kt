package com.mradio.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What a ringing alarm does when another app wants the sound. */
internal enum class AlarmReaction { FULL, QUIET, KEEP, STOP }

/** The rules of a ringing alarm, free of Android so they can be tested. */
internal object AlarmRules {
    /** During a call the alarm stays audible without drowning the voice at the ear. */
    const val QUIET_VOLUME = 0.15f

    /** So soon after the alarm began, another sound is an app acting by itself, not the listener. */
    const val INSIST_MS = 60_000L

    /** [change] is one of AudioManager's AUDIOFOCUS_ values. */
    fun onFocusChange(change: Int, ringingForMs: Long): AlarmReaction = when (change) {
        AudioManager.AUDIOFOCUS_GAIN -> AlarmReaction.FULL
        // A call, an assistant or another alarm: they give the sound back afterwards.
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> AlarmReaction.QUIET
        // For good: later on, the listener is up and has started something else.
        AudioManager.AUDIOFOCUS_LOSS -> if (ringingForMs < INSIST_MS) AlarmReaction.KEEP else AlarmReaction.STOP
        else -> AlarmReaction.KEEP
    }

    /**
     * Whatever Android answers, the alarm rings, only quieter during a call. Android also refuses
     * apps it still sees as being in the background, so a refusal alone says nothing.
     */
    fun whenAsking(inCall: Boolean): AlarmReaction = if (inCall) AlarmReaction.QUIET else AlarmReaction.FULL

    /**
     * A delayed request is answered later by itself. A refused one has to be made again, and one
     * that was granted during an internet call has no later answer that tells when the call is over.
     */
    fun askAgain(answer: Int, inCall: Boolean): Boolean = when (answer) {
        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> false
        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> inCall
        else -> true
    }

    fun inCall(mode: Int): Boolean = mode == AudioManager.MODE_IN_CALL ||
        mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE

    /**
     * Earphones, a car or a speaker that connects while the alarm plays: the listener is up.
     * Not right at the start, when earphones in their case could take the sound with them.
     */
    fun meansAwake(deviceType: Int, ringingForMs: Long): Boolean = ringingForMs >= INSIST_MS && deviceType in setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
    )
}

/**
 * Lets the radio alarm ring as an alarm: at the phone's alarm volume, whatever the media volume is,
 * and also when another app or a call holds the sound. The player can only follow Android's sound
 * focus for media, and then stays silent when it is refused, so the alarm asks for it here.
 *
 * All calls come from the main thread.
 */
internal class AlarmSound(
    context: Context,
    private val useAlarmChannel: (Boolean) -> Unit,
    private val setVolume: (Float) -> Unit,
    private val stopRadio: () -> Unit,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var request: AudioFocusRequest? = null
    private var devicesKnown = false

    val active get() = ringing.value

    fun start() {
        startedAt = clock()
        if (active) {
            // The next alarm rings while the last one still plays.
            askForSound()
            return
        }
        _ringing.value = true
        useAlarmChannel(true)
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            // Granted once a call has ended, which brings the full volume back.
            .setAcceptsDelayedFocusGain(true)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener({ change ->
                if (active) react(AlarmRules.onFocusChange(change, clock() - startedAt))
            }, handler)
            .build()
        request = focus
        askForSound()
        devicesKnown = false
        audio.registerAudioDeviceCallback(devices, handler)
    }

    /** Back to an ordinary radio. Does nothing when no alarm is ringing. */
    fun end() {
        if (!active) return
        _ringing.value = false
        audio.unregisterAudioDeviceCallback(devices)
        handler.removeCallbacks(askAgain)
        setVolume(1f)
        // The player asks for the sound itself first, so other apps don't start in between.
        useAlarmChannel(false)
        request?.let(audio::abandonAudioFocusRequest)
        request = null
    }

    private val askAgain = Runnable { if (active) askForSound() }

    private fun askForSound() {
        val focus = request ?: return
        handler.removeCallbacks(askAgain)
        val answer = audio.requestAudioFocus(focus)
        val inCall = AlarmRules.inCall(audio.mode)
        react(AlarmRules.whenAsking(inCall))
        if (AlarmRules.askAgain(answer, inCall)) handler.postDelayed(askAgain, ASK_AGAIN_MS)
    }

    private fun react(reaction: AlarmReaction) {
        when (reaction) {
            AlarmReaction.FULL -> setVolume(1f)
            AlarmReaction.QUIET -> setVolume(AlarmRules.QUIET_VOLUME)
            AlarmReaction.KEEP -> Unit
            AlarmReaction.STOP -> stopRadio()
        }
    }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            // The first call lists what was connected already.
            if (!devicesKnown) {
                devicesKnown = true
                return
            }
            // The alarm channel also plays on the phone's own speaker, which nobody wants with earphones in.
            if (added.any { it.isSink && AlarmRules.meansAwake(it.type, clock() - startedAt) }) end()
        }
    }

    companion object {
        private const val ASK_AGAIN_MS = 5_000L
        private val _ringing = MutableStateFlow(false)

        /** True while the radio plays on the alarm channel; the volume controls follow it. */
        val ringing: StateFlow<Boolean> = _ringing
    }
}
