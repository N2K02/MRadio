package com.mradio.app
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DashboardVisualContractTest {
    private fun source(name:String):String {
        val path="app/src/main/java/com/mradio/app/$name.kt"
        return listOf(File(path),File("../$path")).first{it.isFile}.readText()
    }
    @Test fun sharedChromeKeepsExistingPlaybackAndStatistics() {
        assertTrue(source("Theme").contains("N2K02Theme { N2K02DashboardTheme(content = content) }"))
        val home=source("MRadioScreen").substringAfter("item(key = \"home-player\")").substringBefore("if (homeTab == RadioDestination.SEARCH) item")
        assertTrue(home.contains("N2K02DashboardStatusChip("))
        assertTrue(home.contains("player.title?.takeIf"))
        assertTrue(home.contains("playOrPause(current, emptyList())"))
        assertTrue(home.contains("StationCommands.PREVIOUS") && home.contains("StationCommands.NEXT"))
        val settings=source("RadioSettings")
        assertTrue(settings.contains("N2K02SettingsToggleRow(title = \"Normalize station volume\""))
        assertTrue(settings.contains("SoundFx.update { it.copy(normalizeVolume = enabled) }"))
        val stats=settings.substringAfter("current == SettingsDestination.STATISTICS").substringBefore("dev.n2k02.updater.N2K02UpdateScreen")
        assertTrue(stats.contains("N2K02DashboardMetricGrid"))
        assertTrue(stats.contains("usage(listeningStats.wifiEstimatedBytes)") && stats.contains("usage(listeningStats.mobileEstimatedBytes)"))
        assertTrue(stats.contains("not measured bytes"))
        assertTrue(settings.contains("N2K02SettingsGroup(title = \"Audio\")"))
        assertTrue(settings.contains("checked = soundSettings.normalizeVolume"))
        assertTrue(settings.contains("FlowRow(")) // wrapping alarm choices at large font
        assertTrue(settings.contains("ListItemDefaults.colors(containerColor = Color.Transparent)"))
        assertFalse(settings.contains("DashboardSettingLink("))
    }
}
