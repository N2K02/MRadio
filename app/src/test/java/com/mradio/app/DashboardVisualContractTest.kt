package com.mradio.app
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DashboardVisualContractTest {
    private fun source(name:String):String {
        val path="app/src/main/java/com/mradio/app/$name.kt"
        return listOf(File(path),File("../$path")).first{it.isFile}.readText()
    }
    @Test fun widgetColorsResolveSharedRolesAtLauncherInflation() {
        val path = "app/src/main/res/"
        fun resource(file: String) = listOf(File(path + file), File("../" + path + file))
            .first { it.isFile }.readText()
        val layout = resource("layout/radio_widget.xml")
        val background = resource("drawable/radio_widget_background.xml")
        assertTrue(background.contains("@color/n2k02_surface_container_low"))
        assertTrue(layout.contains("@color/n2k02_on_surface"))
        assertTrue(layout.contains("@color/n2k02_on_surface_variant"))
        assertTrue(layout.contains("@color/n2k02_control_accent"))
        assertFalse(layout.contains("#FFFFFF") || layout.contains("#D0D0D0") || layout.contains("#BEBEBE"))
        assertTrue(layout.contains("@+id/widget_toggle") && layout.contains("@+id/widget_next"))
    }
    @Test fun selectedStationUsesAccentOnNeutralReadableSurface() {
        val row = source("StationRow")
        assertTrue(row.contains("if (isCurrent) scheme.surfaceContainerHigh"))
        assertTrue(row.contains("if (isCurrent) scheme.primary else scheme.onSurface"))
        assertTrue(row.contains("color = titleInk"))
        assertTrue(row.contains("else scheme.onSurfaceVariant"))
        assertTrue(row.contains("Modifier.border(1.5.dp, scheme.primary, rowShape)"))
        assertTrue(row.contains("selected = isCurrent"))
        assertFalse(row.contains("targetValue = if (isCurrent) MaterialTheme.colorScheme.primaryContainer"))
    }
    @Test fun sharedChromeKeepsExistingPlaybackAndStatistics() {
        assertTrue(source("Theme").contains("N2K02Theme { N2K02DashboardTheme(content = content) }"))
        assertFalse(source("LiveUpdater").contains("UpdateAutoInstallGuard"))
        val activity = source("MainActivity")
        assertTrue(activity.contains("scheme.surface.luminance() > 0.179f"))
        assertTrue(activity.contains("scheme.surfaceColorAtElevation(4.dp).luminance() > 0.179f"))
        assertTrue(activity.contains("isAppearanceLightStatusBars = lightStatus"))
        assertTrue(activity.contains("isAppearanceLightNavigationBars = lightNavigation"))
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
