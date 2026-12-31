package com.mradio.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.draw.clip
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
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (current == SettingsDestination.MAIN) {
                            ListItem(
                                headlineContent = { Text("Playback & audio") },
                                supportingContent = { Text("Auto-play, listening habits and volume") },
                                leadingContent = { Icon(Icons.Rounded.VolumeUp, null) },
                                modifier = Modifier.clickable { onPageChange(SettingsDestination.PLAYBACK) },
                            )
                            ListItem(
                                headlineContent = { Text("Radio alarm") },
                                supportingContent = { Text("Wake up to a station, once or on repeat") },
                                leadingContent = { Icon(Icons.Rounded.Alarm, null) },
                                modifier = Modifier.clickable { onPageChange(SettingsDestination.ALARM) },
                            )
                            ListItem(
                                headlineContent = { Text("Listening statistics") },
                                supportingContent = { Text("Time listened and estimated Wi-Fi / mobile streaming") },
                                leadingContent = { Icon(Icons.Rounded.BarChart, null) },
                                modifier = Modifier.clickable { onPageChange(SettingsDestination.STATISTICS) },
                            )
                            ListItem(
                                headlineContent = { Text("Custom stations") },
                                supportingContent = { Text("Add and edit your own station stream URLs") },
                                leadingContent = { Icon(Icons.Rounded.AddCircleOutline, null) },
                                modifier = Modifier.clickable { onPageChange(SettingsDestination.CUSTOM_STATIONS) },
                            )
                            ListItem(
                                headlineContent = { Text("Backup & restore") },
                                supportingContent = { Text("Export or restore favorites, custom stations, and preferences") },
                                leadingContent = { Icon(Icons.Rounded.Save, null) },
                                modifier = Modifier.clickable { onPageChange(SettingsDestination.BACKUP) },
                            )
                            HorizontalDivider()
                            
                            ListItem(
                                headlineContent = { Text("About & updates") },
                                supportingContent = { Text(if (updateAvailable) "A new update is available" else "App version and update checks") },
                                leadingContent = { Icon(Icons.Rounded.Info, null) },
                                trailingContent = { dev.n2k02.updater.N2K02UpdateBadge(updaterState) },
                                modifier = Modifier.clickable { onPageChange(SettingsDestination.UPDATES) },
                            )
                        } else if (current == SettingsDestination.PLAYBACK) {
                            ListItem(
                                headlineContent = { Text("Auto-play on phone") },
                                supportingContent = { Text(if (habitsEnabled) "Play your usual or last station when opening the app" else "Play the last station when opening the app") },
                                trailingContent = {
                                    Switch(checked = phoneAutoPlay, onCheckedChange = Library::setAutoPlayPhone)
                                },
                                modifier = Modifier.clickable { Library.setAutoPlayPhone(!phoneAutoPlay) },
                            )
                            ListItem(
                                headlineContent = { Text("Auto-play in Android Auto") },
                                supportingContent = { Text(if (habitsEnabled) "Start your usual or last station when Android Auto asks for playback" else "Allow resuming the last station when Android Auto requests playback") },
                                trailingContent = {
                                    Switch(checked = carAutoPlay, onCheckedChange = Library::setAutoPlayAuto)
                                },
                                modifier = Modifier.clickable { Library.setAutoPlayAuto(!carAutoPlay) },
                            )
                            ListItem(
                                headlineContent = { Text("Learn my listening habits") },
                                supportingContent = { Text("Learns which station you play at each time of day and suggests it on Home. It stays on this phone, and turning it off clears it.") },
                                trailingContent = {
                                    Switch(checked = habitsEnabled, onCheckedChange = Library::setHabitsEnabled)
                                },
                                modifier = Modifier.clickable { Library.setHabitsEnabled(!habitsEnabled) },
                            )
                            HorizontalDivider()
                            ListItem(
                                headlineContent = { Text("Normalize station volume") },
                                supportingContent = { Text("Automatically balance quiet and loud radio streams") },
                                trailingContent = {
                                    Switch(
                                        checked = soundSettings.normalizeVolume,
                                        onCheckedChange = { enabled ->
                                            SoundFx.update { it.copy(normalizeVolume = enabled) }
                                        },
                                    )
                                },
                                modifier = Modifier.clickable {
                                    SoundFx.update { it.copy(normalizeVolume = !it.normalizeVolume) }
                                },
                            )
                        } else if (current == SettingsDestination.ALARM) {
                            // Only saved playable stations survive a cold start or device reboot.
                            val available = (Library.myStations() + stationList)
                                .filter { it.streams.isNotEmpty() }
                                .distinctBy { it.id }
                            val chosen = available.firstOrNull { it.id == alarmStationId }
                                ?: available.firstOrNull { it.id == alarm?.stationId }
                                ?: available.firstOrNull()
                            ListItem(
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
                            ListItem(
                                headlineContent = { Text("Repeat") },
                                supportingContent = {
                                    Row(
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
                                ListItem(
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
                            ListItem(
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
                            ListItem(
                                headlineContent = { Text("Good to know") },
                                supportingContent = { Text("The alarm uses the phone's alarm volume, even when media is muted, and comes back after a restart. If the station isn't playing within 40 seconds, an alarm sound plays instead.") },
                            )
                            alarmError?.let { message ->
                                ListItem(headlineContent = {
                                    Text(message, color = MaterialTheme.colorScheme.error)
                                })
                            }
                        } else if (current == SettingsDestination.CUSTOM_STATIONS) {
                            ListItem(
                                headlineContent = { Text("Add station") },
                                supportingContent = { Text("Add an HTTP or HTTPS stream to your favorites") },
                                leadingContent = { Icon(Icons.Rounded.AddCircleOutline, null) },
                                modifier = Modifier.clickable { openStationEditor(null) },
                            )
                            ListItem(
                                headlineContent = { Text("Import station playlist") },
                                supportingContent = { Text(if (stationImporting) "Importing stations…" else "Add stations from an M3U or M3U8 file") },
                                modifier = Modifier.clickable(enabled = !stationImporting) {
                                    stationStatus = null
                                    playlistImportLauncher.launch(
                                        arrayOf("audio/x-mpegurl", "application/x-mpegurl", "text/plain", "application/octet-stream")
                                    )
                                },
                            )
                            ListItem(
                                headlineContent = { Text("Export station playlist") },
                                supportingContent = { Text("Save your custom stations as an M3U playlist") },
                                modifier = Modifier.clickable {
                                    stationStatus = null
                                    playlistExportLauncher.launch("mradio-custom-stations.m3u")
                                },
                            )
                            stationStatus?.let { status ->
                                ListItem(
                                    headlineContent = { Text(status) },
                                    trailingContent = {
                                        TextButton(onClick = { stationStatus = null }) { Text("Dismiss") }
                                    },
                                )
                            }
                            val customs = stationList.filterNot { it.builtIn }
                            if (customs.isEmpty()) {
                                ListItem(headlineContent = { Text("No custom stations yet") })
                            } else {
                                customs.forEach { station ->
                                    ListItem(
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
                        } else if (current == SettingsDestination.BACKUP) {
                            ListItem(
                                headlineContent = { Text("Export backup") },
                                supportingContent = { Text("Save favorites, pinned stations, custom stations, and playback preferences to a JSON file") },
                                leadingContent = { Icon(Icons.Rounded.Save, null) },
                                modifier = Modifier.clickable {
                                    backupStatus = null
                                    exportLauncher.launch("mradio-backup.json")
                                },
                            )
                            ListItem(
                                headlineContent = { Text("Restore backup") },
                                supportingContent = { Text("Replaces your current favorites and saved preferences. Export a copy first.") },
                                leadingContent = { Icon(Icons.Rounded.Restore, null) },
                                modifier = Modifier.clickable {
                                    backupStatus = null
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                                },
                            )
                            backupStatus?.let { message ->
                                ListItem(
                                    headlineContent = { Text(message) },
                                    trailingContent = {
                                        TextButton(onClick = { backupStatus = null }) { Text("Dismiss") }
                                    },
                                )
                            }
                        } else if (current == SettingsDestination.STATISTICS) {
                            val hours = listeningStats.listeningMs / 3_600_000L
                            val minutes = (listeningStats.listeningMs / 60_000L) % 60L
                            fun usage(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
                            ListItem(
                                headlineContent = { Text("Listening time") },
                                supportingContent = { Text("${hours}h ${minutes}m") },
                            )
                            HorizontalDivider()
                            ListItem(
                                headlineContent = { Text("Wi-Fi · estimated") },
                                supportingContent = { Text(usage(listeningStats.wifiEstimatedBytes)) },
                            )
                            ListItem(
                                headlineContent = { Text("Mobile data · estimated") },
                                supportingContent = { Text(usage(listeningStats.mobileEstimatedBytes)) },
                            )
                            ListItem(
                                headlineContent = { Text("Other or unidentified network · estimated") },
                                supportingContent = { Text(usage(listeningStats.unknownNetworkEstimatedBytes)) },
                            )
                            ListItem(
                                headlineContent = { Text("How this is calculated") },
                                supportingContent = {
                                    Text("Listening time counts active playback only. Network use is estimated from the reported stream bitrate, not measured bytes. When the station does not report a bitrate, its consumption is excluded. Buffering, artwork, searches, and HTTP overhead are not counted.")
                                },
                            )
                            if (listeningStats.unestimatedMs > 0L) {
                                ListItem(
                                    headlineContent = { Text("Playback with unknown bitrate") },
                                    supportingContent = { Text("${listeningStats.unestimatedMs / 60_000L} minutes not included in data estimates") },
                                )
                            }
                            ListItem(
                                headlineContent = { Text("Reset listening statistics") },
                                supportingContent = { Text("Clear stored time and usage estimates") },
                                trailingContent = {
                                    TextButton(onClick = Library::clearListeningStats) { Text("Reset") }
                                },
                            )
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
