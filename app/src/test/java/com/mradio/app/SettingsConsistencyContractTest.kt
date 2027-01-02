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
        assertTrue(menu.contains("N2K02SettingsRow(title = \"Playback & audio\""))
        assertTrue(menu.contains("N2K02SettingsRow(title = \"About & updates\""))
        assertFalse(menu.contains("N2K02SettingsRow(title = \"Logs\""))
        assertTrue(menu.indexOf("N2K02SettingsGroup(title = \"Listening\")") < menu.indexOf("N2K02SettingsGroup(title = \"Library\")"))
        assertTrue(menu.indexOf("N2K02SettingsDivider()") < menu.indexOf("N2K02SettingsGroup(title = \"App\")"))
        assertTrue(menu.indexOf("N2K02SettingsGroup(title = \"App\")") < menu.indexOf("N2K02SettingsRow(title = \"About & updates\""))
        assertTrue(menu.contains("N2K02UpdateBadge(updaterState)"))
        assertTrue(menu.contains("onPageChange(SettingsDestination.UPDATES)"))
    }
}
