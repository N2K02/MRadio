package com.mradio.app
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class SettingsConsistencyContractTest {
    @Test fun updatesStayBelowDividerWithoutLogViewer() {
        val relative = "app/src/main/java/com/mradio/app/RadioSettings.kt"
        val menu = listOf(File(relative), File("../$relative")).first { it.isFile }.readText()
            .substringAfter("if (current == SettingsDestination.MAIN) {")
            .substringBefore("} else if (current == SettingsDestination.PLAYBACK)")
        // The shared header already names the page.
        assertFalse(menu.contains("Make listening your own"))
        assertTrue(menu.contains("DashboardSettingLink(\"Playback & audio\""))
        assertTrue(menu.contains("DashboardSettingLink(\"About & updates\""))
        assertFalse(menu.contains("DashboardSettingLink(\"Logs\""))
        assertTrue(menu.indexOf("HorizontalDivider()") < menu.indexOf("DashboardSettingLink(\"About & updates\""))
    }
}
