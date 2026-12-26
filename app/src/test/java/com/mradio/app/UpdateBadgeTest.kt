package com.mradio.app

import dev.n2k02.updater.UpdateStatus
import dev.n2k02.updater.hasPendingUpdate
import org.junit.Assert.assertFalse
import org.junit.Test

class UpdateBadgeTest {
    @Test fun settledStatesShowNoBadge() {
        assertFalse(UpdateStatus.Idle.hasPendingUpdate())
        assertFalse(UpdateStatus.Checking.hasPendingUpdate())
        assertFalse(UpdateStatus.Current.hasPendingUpdate())
    }
}
