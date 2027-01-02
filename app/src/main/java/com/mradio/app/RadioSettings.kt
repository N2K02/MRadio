@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.mradio.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import dev.n2k02.updater.hasPendingUpdate
import dev.n2k02.theme.N2K02DashboardPanel
import dev.n2k02.theme.N2K02DashboardSectionHeader
import dev.n2k02.theme.N2K02DashboardMetricGrid
import dev.n2k02.theme.N2K02DashboardMetricItem
import dev.n2k02.theme.N2K02SettingsGroup
import dev.n2k02.theme.N2K02SettingsRow
import dev.n2k02.theme.N2K02SettingsToggleRow
import dev.n2k02.theme.N2K02SettingsDivider
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated settings navigation, separate from playback state.
 * Only exposes actions already supported by the application.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadioSettings(
    versionDescription: String,
    onCheckUpdates: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    page: SettingsDestination = SettingsDestination.MAIN,
    onPageChange: (SettingsDestination) -> Unit = {},
) {
    val phoneAutoPlay by Library.autoPlayPhone.collectAsState()
    val carAutoPlay by Library.autoPlayAuto.collectAsState()
    val soundSettings by SoundFx.settings.collectAsState()
    val experimentalEnabled by LiveUpdater.experimentalEnabled.collectAsState()
    val updaterState by LiveUpdater.controller.status.collectAsState()
    val updateAvailable = updaterState.hasPendingUpdate()
    val listeningStats by Library.listeningStats.collectAsState()
    val stationList by Library.stations.collectAsState()
    val alarm by RadioAlarm.alarm.collectAsState()
    val habitsEnabled by Library.habitsEnabled.collectAsState()
    var alarmRepeat by rememberSaveable { mutableStateOf(alarm?.repeat ?: AlarmRepeat.ONCE) }
    var alarmStationId by rememberSaveable { mutableStateOf("") }
    var alarmMenuOpen by remember { mutableStateOf(false) }
    var alarmError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var backupStatus by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            backupStatus = runCatching {
                val json = Library.exportBackup()
                context.contentResolver.openOutputStream(uri, "wt")?.use {
                    it.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Could not open destination file")
                "Backup exported successfully"
            }.getOrElse { "Export failed: ${it.message ?: "Unknown error"}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            backupStatus = runCatching {
                val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val output = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (true) {
                        val count = stream.read(chunk)
                        if (count < 0) break
                        require(output.size() + count <= 1_000_000) { "Backup is too large" }
                        output.write(chunk, 0, count)
                    }
                    output.toString(Charsets.UTF_8.name())
                } ?: error("Could not read backup file")
                val count = Library.restoreBackup(json)
                "Restored $count favorite stations and settings"
            }.getOrElse { "Restore failed: ${it.message ?: "Invalid backup"}" }
        }
    }
    var stationStatus by remember { mutableStateOf<String?>(null) }
    var stationImporting by remember { mutableStateOf(false) }
    val settingsScope = rememberCoroutineScope()
    val playlistExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        if (uri != null) {
            stationStatus = runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                    stream.write(Library.exportCustomPlaylist().toByteArray(Charsets.UTF_8))
                } ?: error("Could not create playlist")
                "Playlist exported"
            }.getOrElse { "Export failed: ${it.message}" }
        }
    }
    val playlistImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && !stationImporting) {
            stationImporting = true
            stationStatus = "Importing stations…"
            settingsScope.launch {
                try {
                    val imported = withContext(Dispatchers.IO) {
                        val data = context.contentResolver.openInputStream(uri)?.use {
                            BoundedRadioInput.readUtf8(it, BoundedRadioInput.LOCAL_PLAYLIST_BYTES)
                        } ?: error("Could not read playlist")
                        Library.importCustomPlaylist(data)
                    }
                    stationStatus = "Imported $imported stations"
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    stationStatus = "Import failed: ${error.message ?: "Invalid playlist"}"
                } finally {
                    stationImporting = false
                }
            }
        }
    }
    var editingStation by remember { mutableStateOf<Station?>(null) }
    var stationEditorOpen by remember { mutableStateOf(false) }
    var stationName by remember { mutableStateOf("") }
    var stationUrl by remember { mutableStateOf("") }
    var stationTags by remember { mutableStateOf("") }
    var stationCountry by remember { mutableStateOf("MU") }
    var deleteTarget by remember { mutableStateOf<Station?>(null) }
    fun openStationEditor(station: Station?) {
        editingStation = station
        stationName = station?.name.orEmpty()
        stationUrl = station?.streams?.firstOrNull().orEmpty()
        stationTags = station?.tags.orEmpty()
        stationCountry = station?.country ?: "MU"
        stationStatus = null
        stationEditorOpen = true
    }
    // The settings content is embedded in the parent Scaffold, so bottom navigation
    // stays visible. System Back returns to the main Settings list from subsections.
    BackHandler(enabled = page != SettingsDestination.MAIN) { onPageChange(SettingsDestination.MAIN) }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AnimatedContent(
                    targetState = page,
                    modifier = Modifier.fillMaxSize(),
                    label = "Settings navigation",
                ) { current ->
                    run {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (current == SettingsDestination.MAIN) {
                            N2K02SettingsGroup(title = "Listening") {
                                N2K02SettingsRow(title = "Playback & audio", subtitle = "Auto-play, listening habits and volume", icon = Icons.Rounded.VolumeUp,
                                    onClick = { onPageChange(SettingsDestination.PLAYBACK) })
                                N2K02SettingsDivider()
                                N2K02SettingsRow(title = "Radio alarm", subtitle = "Wake up to a station, once or on repeat", icon = Icons.Rounded.Alarm,
                                    onClick = { onPageChange(SettingsDestination.ALARM) })
                                N2K02SettingsDivider()
                                N2K02SettingsRow(title = "Listening statistics", subtitle = "Time listened and estimated Wi-Fi / mobile streaming", icon = Icons.Rounded.BarChart,
                                    onClick = { onPageChange(SettingsDestination.STATISTICS) })
                            }
                            N2K02SettingsGroup(title = "Library") {
                                N2K02SettingsRow(title = "Custom stations", subtitle = "Add and edit your own station stream URLs", icon = Icons.Rounded.AddCircleOutline,
                                    onClick = { onPageChange(SettingsDestination.CUSTOM_STATIONS) })
                                N2K02SettingsDivider()
                                N2K02SettingsRow(title = "Backup & restore", subtitle = "Export or restore favorites, custom stations, and preferences", icon = Icons.Rounded.Save,
                                    onClick = { onPageChange(SettingsDestination.BACKUP) })
                            }
                            N2K02SettingsGroup(title = "App") {
                                N2K02SettingsRow(title = "About & updates",
                                    subtitle = if (updateAvailable) "A new update is available" else "App version and update checks",
                                    icon = Icons.Rounded.Info, onClick = { onPageChange(SettingsDestination.UPDATES) },
                                    trailing = { dev.n2k02.updater.N2K02UpdateBadge(updaterState) })
                            }
                        } else if (current == SettingsDestination.PLAYBACK) {
                            N2K02SettingsGroup(title = "Auto-play") {
                                N2K02SettingsToggleRow(title = "Auto-play on phone",
                                    subtitle = if (habitsEnabled) "Play your usual or last station when opening the app" else "Play the last station when opening the app",
                                    checked = phoneAutoPlay, onCheckedChange = Library::setAutoPlayPhone)
                                N2K02SettingsDivider()
                                N2K02SettingsToggleRow(title = "Auto-play in Android Auto",
                                    subtitle = if (habitsEnabled) "Start your usual or last station when Android Auto asks for playback" else "Allow resuming the last station when Android Auto requests playback",
                                    checked = carAutoPlay, onCheckedChange = Library::setAutoPlayAuto)
                                N2K02SettingsDivider()
                                N2K02SettingsToggleRow(title = "Learn my listening habits",
                                    subtitle = "Learns which station you play at each time of day and suggests it on Home. It stays on this phone, and turning it off clears it.",
                                    checked = habitsEnabled, onCheckedChange = Library::setHabitsEnabled)
                            }
                            N2K02SettingsGroup(title = "Audio") {
                                N2K02SettingsToggleRow(title = "Normalize station volume",
                                    subtitle = "Automatically balance quiet and loud radio streams", icon = Icons.Rounded.VolumeUp,
                                    checked = soundSettings.normalizeVolume, onCheckedChange = { enabled ->
                                        SoundFx.update { it.copy(normalizeVolume = enabled) }
                                    })
                            }
                        } else if (current == SettingsDestination.ALARM) {
                            // Only saved playable stations survive a cold start or device reboot.
                            val available = (Library.myStations() + stationList)
                                .filter { it.streams.isNotEmpty() }
                                .distinctBy { it.id }
                            val chosen = available.firstOrNull { it.id == alarmStationId }
                                ?: available.firstOrNull { it.id == alarm?.stationId }
                                ?: available.firstOrNull()
                            N2K02SettingsGroup(title = "Schedule") {
                            ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = { Text("Alarm station") },
                                supportingContent = { Text(chosen?.name ?: "No stations available") },
                                trailingContent = {
                                    androidx.compose.foundation.layout.Box {
                                        TextButton(onClick = { alarmMenuOpen = true }) { Text("Choose") }
                                        androidx.compose.material3.DropdownMenu(
                                            expanded = alarmMenuOpen,
                                            onDismissRequest = { alarmMenuOpen = false },
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                                        ) {
                                            available.forEach { station ->
                                                androidx.compose.material3.DropdownMenuItem(
                                                    text = { Text(station.name) },
                                                    onClick = {
                                                        alarmStationId = station.id
                                                        alarmMenuOpen = false
                                                    },
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                            N2K02SettingsDivider()
                            ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = { Text("Repeat") },
                                supportingContent = {
                                    FlowRow(
                                        modifier = Modifier.padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        AlarmRepeat.entries.forEach { option ->
                                            FilterChip(
                                                selected = alarmRepeat == option,
                                                onClick = { alarmRepeat = option },
                                                label = { Text(option.label) },
                                            )
                                        }
                                    }
                                },
                            )
                            alarm?.let { next ->
                                N2K02SettingsDivider()
                                ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    headlineContent = { Text("Upcoming alarm") },
                                    supportingContent = {
                                        val time = java.text.DateFormat.getDateTimeInstance(
                                            java.text.DateFormat.MEDIUM,
                                            java.text.DateFormat.SHORT,
                                        ).format(java.util.Date(next.at))
                                        val stationName = available.firstOrNull {
                                            it.id == next.stationId
                                        }?.name ?: "Station unavailable"
                                        val repeat = if (next.repeat == AlarmRepeat.ONCE) "" else " · ${next.repeat.label}"
                                        Text("$time · $stationName$repeat")
                                    },
                                    trailingContent = {
                                        TextButton(onClick = { RadioAlarm.cancel(context) }) { Text("Cancel") }
                                    },
                                )
                            }
                            N2K02SettingsDivider()
                            ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = { Text(if (alarm == null) "Set alarm" else "Change alarm") },
                                supportingContent = { Text("Choose a time. It rings at the next matching day.") },
                                leadingContent = { Icon(Icons.Rounded.Alarm, null) },
                                modifier = Modifier.clickable {
                                    if (chosen == null) {
                                        alarmError = "Add or select a station first"
                                    } else if (!RadioAlarm.canSchedule(context)) {
                                        alarmError = "Allow exact alarms in Android settings, then return to schedule."
                                        runCatching { RadioAlarm.requestPermission(context) }
                                    } else {
                                        val shown = alarm?.let { it.hour to it.minute }
                                            ?: java.time.LocalTime.now().let { it.hour to it.minute }
                                        android.app.TimePickerDialog(
                                            context,
                                            { _, hour, minute ->
                                                alarmError = runCatching {
                                                    RadioAlarm.schedule(context, hour, minute, chosen.id, alarmRepeat)
                                                    null
                                                }.getOrElse { it.message ?: "Could not schedule alarm" }
                                            },
                                            shown.first,
                                            shown.second,
                                            android.text.format.DateFormat.is24HourFormat(context),
                                        ).show()
                                    }
                                },
                            )
                            }
                            N2K02SettingsGroup {
                            ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = { Text("Good to know") },
                                supportingContent = { Text("The alarm uses the phone's alarm volume, even when media is muted, and comes back after a restart. If the station isn't playing within 40 seconds, an alarm sound plays instead.") },
                            )
                            alarmError?.let { message ->
                                ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent),headlineContent = {
                                    Text(message, color = MaterialTheme.colorScheme.error)
                                })
                            }
                            }
                        } else if (current == SettingsDestination.CUSTOM_STATIONS) {
                            N2K02SettingsGroup(title = "Manage stations") {
                                N2K02SettingsRow(title = "Add station", subtitle = "Add an HTTP or HTTPS stream to your favorites",
                                    icon = Icons.Rounded.AddCircleOutline, onClick = { openStationEditor(null) })
                                N2K02SettingsDivider()
                                N2K02SettingsRow(title = "Import station playlist",
                                    subtitle = if (stationImporting) "Importing stations…" else "Add stations from an M3U or M3U8 file",
                                    icon = Icons.Rounded.Restore, enabled = !stationImporting, onClick = {
                                        stationStatus = null
                                        playlistImportLauncher.launch(
                                            arrayOf("audio/x-mpegurl", "application/x-mpegurl", "text/plain", "application/octet-stream")
                                        )
                                    })
                                N2K02SettingsDivider()
                                N2K02SettingsRow(title = "Export station playlist", subtitle = "Save your custom stations as an M3U playlist",
                                    icon = Icons.Rounded.Save, onClick = {
                                        stationStatus = null
                                        playlistExportLauncher.launch("mradio-custom-stations.m3u")
                                    })
                            }
                            stationStatus?.let { status ->
                                N2K02SettingsGroup {
                                    N2K02SettingsRow(title = status, trailing = {
                                        TextButton(onClick = { stationStatus = null }) { Text("Dismiss") }
                                    })
                                }
                            }
                            val customs = stationList.filterNot { it.builtIn }
                            N2K02SettingsGroup(title = "Saved custom stations") {
                                if (customs.isEmpty()) {
                                    N2K02SettingsRow(title = "No custom stations yet")
                                } else {
                                    customs.forEachIndexed { index, station ->
                                        if (index > 0) N2K02SettingsDivider()
                                        ListItem(
                                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                            headlineContent = { Text(station.name) },
                                            supportingContent = { Text(station.streams.firstOrNull().orEmpty(), maxLines = 1) },
                                            modifier = Modifier.clickable { openStationEditor(station) },
                                            trailingContent = {
                                                IconButton(onClick = { deleteTarget = station }) {
                                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${station.name}")
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        } else if (current == SettingsDestination.BACKUP) {
                            N2K02SettingsGroup(title = "Backup file") {
                                N2K02SettingsRow(title = "Export backup",
                                    subtitle = "Save favorites, pinned stations, custom stations, and playback preferences to a JSON file",
                                    icon = Icons.Rounded.Save, onClick = {
                                        backupStatus = null
                                        exportLauncher.launch("mradio-backup.json")
                                    })
                                N2K02SettingsDivider()
                                N2K02SettingsRow(title = "Restore backup",
                                    subtitle = "Replaces your current favorites and saved preferences. Export a copy first.",
                                    icon = Icons.Rounded.Restore, onClick = {
                                        backupStatus = null
                                        importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                                    })
                            }
                            backupStatus?.let { message ->
                                N2K02SettingsGroup {
                                    N2K02SettingsRow(title = message, trailing = {
                                        TextButton(onClick = { backupStatus = null }) { Text("Dismiss") }
                                    })
                                }
                            }
                        } else if (current == SettingsDestination.STATISTICS) {
                            val hours = listeningStats.listeningMs / 3_600_000L
                            val minutes = (listeningStats.listeningMs / 60_000L) % 60L
                            fun usage(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
                            N2K02DashboardPanel(Modifier.fillMaxWidth()) {
                                N2K02DashboardSectionHeader("Listening & data usage", Icons.Rounded.BarChart,
                                    subtitle = "Active listening and estimated consumption")
                                N2K02DashboardMetricGrid(listOf(
                                    N2K02DashboardMetricItem("Listening time", "${hours}h ${minutes}m", Icons.Rounded.Alarm),
                                    N2K02DashboardMetricItem("Wi-Fi · estimated", usage(listeningStats.wifiEstimatedBytes)),
                                    N2K02DashboardMetricItem("Mobile data · estimated", usage(listeningStats.mobileEstimatedBytes)),
                                    N2K02DashboardMetricItem("Other or unidentified network · estimated", usage(listeningStats.unknownNetworkEstimatedBytes)),
                                ), compact = true)
                            }
                            N2K02SettingsGroup(title = "Estimates") {
                                N2K02SettingsRow(title = "How this is calculated", subtitle =
                                    "Listening time counts active playback only. Network use is estimated from the reported stream bitrate, not measured bytes. When the station does not report a bitrate, its consumption is excluded. Buffering, artwork, searches, and HTTP overhead are not counted.")
                                if (listeningStats.unestimatedMs > 0L) {
                                    N2K02SettingsDivider()
                                    N2K02SettingsRow(title = "Playback with unknown bitrate",
                                        subtitle = "${listeningStats.unestimatedMs / 60_000L} minutes not included in data estimates")
                                }
                            }
                            N2K02SettingsGroup {
                                N2K02SettingsRow(title = "Reset listening statistics", subtitle = "Clear stored time and usage estimates", trailing = {
                                    TextButton(onClick = Library::clearListeningStats) { Text("Reset") }
                                })
                            }
                        } else {
                            dev.n2k02.updater.N2K02UpdateScreen(
                                controller = LiveUpdater.controller,
                                installGuard = LiveUpdater.installGuard,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                experimentalEnabled = experimentalEnabled,
                                onExperimentalEnabledChange = LiveUpdater::setExperimentalEnabled,
                            )
                        }
                    }
                    }
                }
        }
        if (stationEditorOpen) {
            AlertDialog(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                onDismissRequest = { stationEditorOpen = false },
                title = { Text(if (editingStation == null) "Add station" else "Edit station") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = stationName, onValueChange = { stationName = it },
                            label = { Text("Station name") }, singleLine = true,
                        )
                        OutlinedTextField(
                            value = stationUrl, onValueChange = { stationUrl = it },
                            label = { Text("Stream URL (http or https)") }, singleLine = true,
                        )
                        OutlinedTextField(
                            value = stationTags, onValueChange = { stationTags = it },
                            label = { Text("Genres (comma separated)") }, singleLine = true,
                        )
                        OutlinedTextField(
                            value = stationCountry, onValueChange = { stationCountry = it },
                            label = { Text("Country code (e.g. MU)") }, singleLine = true,
                        )
                        stationStatus?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        runCatching {
                            Library.saveCustomStation(
                                editingStation?.id, stationName, stationUrl, stationTags, stationCountry,
                            )
                        }.onSuccess {
                            stationEditorOpen = false
                        }.onFailure {
                            stationStatus = it.message ?: "Could not save station"
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { stationEditorOpen = false }) { Text("Cancel") } },
            )
        }
        deleteTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text("Delete ${target.name}?") },
                text = { Text("Remove this custom station and its favorite entry?") },
                confirmButton = {
                    TextButton(onClick = {
                        runCatching { Library.deleteCustomStation(target.id) }
                            .onFailure { stationStatus = it.message }
                        deleteTarget = null
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
            )
        }
}
