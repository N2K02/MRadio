package com.mradio.app

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackToggleTest {
    @Test fun aConnectingStationCanBePaused() {
        assertTrue(PlaybackToggle.shouldPause(true, Player.STATE_BUFFERING))
        assertTrue(PlaybackToggle.shouldPause(true, Player.STATE_READY))
        assertTrue(PlaybackToggle.shouldPause(true, Player.STATE_IDLE, reconnecting = true))
    }

    @Test fun aStoppedFailedOrPausedStationStartsAgain() {
        assertFalse(PlaybackToggle.shouldPause(true, Player.STATE_IDLE))
        assertFalse(PlaybackToggle.shouldPause(true, Player.STATE_ENDED))
        assertFalse(PlaybackToggle.shouldPause(false, Player.STATE_READY))
        assertFalse(PlaybackToggle.shouldPause(false, Player.STATE_IDLE, reconnecting = true))
    }

    @Test fun widgetTextFollowsPlayback() {
        assertEquals("LIVE · Playing", WidgetStatus.text(playing = true, active = true))
        assertEquals("Connecting…", WidgetStatus.text(playing = false, active = true))
        assertEquals("Tap play to listen", WidgetStatus.text(playing = false, active = false))
    }
}
