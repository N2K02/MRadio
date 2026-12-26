package com.mradio.app

import androidx.media3.common.Player

/** The widget's second line. */
internal object WidgetStatus {
    fun text(playing: Boolean, active: Boolean): String = when {
        playing -> "LIVE · Playing"
        active -> "Connecting…"
        else -> "Tap play to listen"
    }
}

/**
 * One play/pause rule for the notification, home-screen widget and Quick Settings tile.
 * A station that is still connecting can be paused; one that stopped or failed starts again.
 */
internal object PlaybackToggle {
    fun shouldPause(playWhenReady: Boolean, playbackState: Int, reconnecting: Boolean = false): Boolean =
        playWhenReady && (reconnecting ||
            playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY)

    fun isActive(player: Player, reconnecting: Boolean = false): Boolean =
        shouldPause(player.playWhenReady, player.playbackState, reconnecting)

    fun toggle(player: Player, reconnecting: Boolean = false) {
        if (isActive(player, reconnecting)) {
            player.pause()
            return
        }
        when (player.playbackState) {
            Player.STATE_IDLE -> player.prepare()
            Player.STATE_ENDED -> player.seekToDefaultPosition()
        }
        player.play()
    }
}
