package com.mradio.app

import android.os.Bundle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.BorderStroke
import dev.n2k02.theme.N2K02DashboardTone
import dev.n2k02.theme.N2K02DashboardStatusChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** What the player is doing, mirrored from the MediaController for Compose. */
@Stable
class PlayerUi {
    var mediaId by mutableStateOf<String?>(null)
    var isPlaying by mutableStateOf(false)
    var playWhenReady by mutableStateOf(false)
    var buffering by mutableStateOf(false)
    var preparing by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var title by mutableStateOf<String?>(null)
}

@Composable
private fun rememberPlayerUi(controller: MediaController?): PlayerUi {
    val ui = remember { PlayerUi() }
    DisposableEffect(controller) {
        val c = controller
        if (c == null) {
            onDispose { }
        } else {
            fun sync() {
                ui.mediaId = c.currentMediaItem?.mediaId
                ui.isPlaying = c.isPlaying
                ui.playWhenReady = c.playWhenReady
                ui.buffering = c.playbackState == Player.STATE_BUFFERING ||
                    (c.playWhenReady && c.currentMediaItem != null &&
                        (c.playbackState == Player.STATE_IDLE || c.playbackState == Player.STATE_ENDED))
                if (c.isPlaying || !c.playWhenReady || c.playerError != null) ui.preparing = false
                ui.failed = c.playerError != null
                ui.title = c.mediaMetadata.title?.toString()
            }
            sync()
            val listener = object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = sync()
            }
            c.addListener(listener)
            onDispose { c.removeListener(listener) }
        }
    }
    return ui
}

/** "MU" -> "Mauritius", "WW" -> "Worldwide". */
private fun placeName(place: String) = if (place == Directory.WORLDWIDE) "Worldwide" else countryName(place)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MRadioScreen(
    controller: MediaController?,
    onExit: () -> Unit,
    onSaveSharedStreamRequested: (String) -> Unit,
) {
    val stations by Library.stations.collectAsState()
    val mine by Library.mine.collectAsState()
    val pinned by Library.pinned.collectAsState()
    val broken by Library.broken.collectAsState()
    val hidden by Library.hidden.collectAsState()
    val player = rememberPlayerUi(controller)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val context = LocalContext.current

    var query by rememberSaveable { mutableStateOf("") }
    var homeTab by rememberSaveable { mutableStateOf(RadioDestination.HOME) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var selectedGenre by rememberSaveable { mutableStateOf("All genres") }
    var stationSort by rememberSaveable { mutableStateOf("Default") }
    var workingOnly by rememberSaveable { mutableStateOf(false) }
    var place by rememberSaveable { mutableStateOf(Library.place) }
    var pickCountry by remember { mutableStateOf(false) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var infoFor by remember { mutableStateOf<Station?>(null) }
    var confirmHideStation by remember { mutableStateOf<Station?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    var settingsMenu by remember { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsDestination.MAIN) }
    val updateState by LiveUpdater.controller.status.collectAsState()

    BackHandler(enabled = settingsMenu && settingsPage == SettingsDestination.MAIN) {
        settingsMenu = false
        homeTab = RadioDestination.HOME
    }

    BackHandler(enabled = homeTab != RadioDestination.HOME && !settingsMenu && !playerOpen && infoFor == null && !showHidden && !pickCountry && confirmHideStation == null) {
        homeTab = RadioDestination.HOME
        query = ""
    }

    // Tap a section title to fold its list away. Kept across rotation and process restarts.
    // Reorder mode for Favourite Radios: up/down arrows replace the remove button.
    var arranging by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(true) }

    fun choosePlace(p: String) {
        place = p
        Library.place = p
    }

    // Long lists show a page at a time, with "Show more" at the end.
    var moreShown by remember(place) { mutableIntStateOf(PAGE) }
    var onlineShown by remember(query, place) { mutableIntStateOf(PAGE) }

    // "More from …": popular stations in the chosen place, from every directory, merged.
    var discovered by remember(place) { mutableStateOf<List<Station>?>(null) }
    var discoverFailed by remember { mutableStateOf(false) }
    var discoverKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(place, discoverKey) {
        discoverFailed = false
        runCatching {
            Directory.popular(place).collect {
                discovered = it
                if (place == Directory.MAURITIUS) Library.setDiscovered(it) else Library.remember(it)
            }
        }.onFailure {
            // Leaving the screen or changing country cancels this; that is not a failure.
            if (it is kotlinx.coroutines.CancellationException) throw it
            if (discovered == null) discoverFailed = true
        }
    }

    // Online search in the chosen place, after a short pause in typing. Grows as Streema stations are checked.
    var online by remember { mutableStateOf<List<Station>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    LaunchedEffect(query, place) {
        online = null
        searchFailed = false
        searching = false
        if (query.isBlank()) return@LaunchedEffect
        delay(450)
        searching = true
        runCatching {
            Directory.search(query, place).collect {
                online = it
                Library.remember(it)
            }
        }.onFailure {
            // Typing on cancels the previous search; the new one keeps its own state.
            if (it is kotlinx.coroutines.CancellationException) throw it
            if (online == null) searchFailed = true
        }
        searching = false
    }

    val availableGenres = remember(stations, discovered, online) {
        (stations + discovered.orEmpty() + online.orEmpty())
            .flatMap { it.tags.split(',') }
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(18).map { it.key }
    }
    fun filtered(items: List<Station>): List<Station> = StationFilter.apply(
        stations = items,
        genre = selectedGenre,
        workingOnly = workingOnly,
        brokenIds = broken.keys,
        sortByName = stationSort == "Name",
    )
    val myList = remember(stations, mine, pinned, hidden) { Library.myStations() }
    val moreList = remember(stations, mine, discovered, place, hidden) {
        Library.moreStations(discovered.orEmpty(), mauritius = place == Directory.MAURITIUS)
    }
    // Home favourites must not disappear when filters are changed on the Search page.
    val visibleMine = myList
    val visibleMore = remember(moreList, selectedGenre, stationSort, workingOnly, broken) {
        filtered(moreList)
    }
    val localResults = remember(query, selectedGenre, stationSort, workingOnly, broken, stations, hidden) {
        filtered(Library.searchLocal(query))
    }
    val onlineResults = remember(online, selectedGenre, stationSort, workingOnly, broken, hidden, stations) {
        online?.let { result ->
            filtered(result.filterNot { station -> Library.known(station) || Library.isHidden(station) })
        }
    }

    val current = player.mediaId?.let { id -> Library.find(id) }
    val recent by Library.recent.collectAsState()
    val recentList = remember(recent, mine, hidden, player.mediaId) {
        RecentStations.forHome(recent, mine, hidden.keys, player.mediaId)
    }
    // With nothing playing, the player card offers the usual station for this time of day,
    // or else the last one. Checked again every few minutes while Home stays open.
    val habitsEnabled by Library.habitsEnabled.collectAsState()
    val offer by produceState<StationOffer?>(null, player.mediaId, stations, hidden, habitsEnabled) {
        while (true) {
            value = if (player.mediaId != null) null else
                Library.usualStation()?.let { StationOffer(it, usual = true) }
                    ?: Library.lastPlayed?.let(Library::find)
                        ?.takeIf { !Library.isHidden(it) }?.let { StationOffer(it, usual = false) }
            delay(5 * 60_000L)
        }
    }
    val currentBroken = current != null && current.id in broken

    fun playOrPause(station: Station, from: List<Station>) {
        val c = controller ?: return
        if (player.mediaId == station.id && !player.failed) {
            if (c.playWhenReady) { player.preparing = false; c.pause() } else { player.preparing = true; c.play() }
        } else {
            Library.setBrowsing(from)
            Library.remember(listOf(station))
            player.preparing = true
            c.setMediaItem(MediaItem.Builder().setMediaId(station.id).build())
            c.prepare()
            c.play()
        }
    }

    fun retry(station: Station) {
        val c = controller ?: return
        player.preparing = true
        c.setMediaItem(MediaItem.Builder().setMediaId(station.id).build())
        c.prepare()
        c.play()
    }

    fun announce(text: String, undo: (() -> Unit)?) {
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            val result = snackbar.showSnackbar(
                text,
                actionLabel = if (undo != null) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    fun addToMine(station: Station) {
        val id = Library.addToMine(station)
        announce("${station.name} added to Favourite Radios") { Library.removeFromMine(id) }
    }

    fun removeFromMine(station: Station) {
        Library.removeFromMine(station.id)
        announce("${station.name} removed from Favourite Radios") { Library.addToMine(station) }
    }

    fun togglePlayerFavourite(station: Station) {
        if (TransientStations.isAlarm(station.id)) {
            announce("The alarm sound isn't a station", null)
            return
        }
        if (station.id.startsWith("external:")) {
            val url = station.streams.firstOrNull() ?: return
            val saved = Library.favouriteForStream(url)
            if (saved != null) removeFromMine(saved)
            else onSaveSharedStreamRequested(url)
        } else if (Library.inMine(station)) removeFromMine(station)
        else addToMine(station)
    }

    fun removeCompletely(station: Station) {
        val wasMine = Library.inMine(station)
        Library.hide(station)
        if (player.mediaId == station.id) controller?.stop()
        announce("${station.name} removed") {
            Library.unhide(normalizeName(station.name))
            if (wasMine) Library.addToMine(station)
        }
    }

    // A clear message when the playing radio can't be reached.
    LaunchedEffect(player.failed, currentBroken, current?.id) {
        val station = current ?: return@LaunchedEffect
        if (player.failed && currentBroken) {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                "${station.name} isn't available right now",
                actionLabel = "Details",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) infoFor = station
        }
    }

    @Composable
    fun StationItem(station: Station, inMineSection: Boolean, list: List<Station>, modifier: Modifier) {
        val isMine = station.id in mine || Library.inMine(station)
        StationRow(
            station = station,
            isCurrent = player.mediaId == station.id,
            isPlaying = player.mediaId == station.id && player.isPlaying,
            isPlayRequested = player.mediaId == station.id && player.playWhenReady,
            inMineSection = inMineSection,
            isMine = isMine,
            isBroken = station.id in broken,
            fromDirectory = !Library.known(station),
            onClick = { focus.clearFocus(); playOrPause(station, list) },
            onHeart = { if (isMine) removeFromMine(station) else addToMine(station) },
            onRemove = { removeFromMine(station) },
            isPinned = station.id in pinned,
            onPin = if (inMineSection) ({ Library.togglePinned(station.id) }) else null,
            onInfo = { infoFor = station },
            onShare = {
                val stream = Library.orderedStreams(station).firstOrNull {
                    it.startsWith("https://", ignoreCase = true) ||
                        it.startsWith("http://", ignoreCase = true)
                }
                val description = buildString {
                    append(station.name)
                    if (station.tags.isNotBlank()) append(" · ").append(station.subtitle)
                    if (stream != null) {
                        append("\nListen in MRadio: ")
                        append(MRadioShareLinks.forStream(stream))
                    }
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, station.name)
                    putExtra(Intent.EXTRA_TEXT, description)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(intent, "Share station"))
                }.onFailure {
                    announce("No app available for sharing", null)
                }
            },
            onCopyInfo = {
                val details = buildString {
                    appendLine(station.name)
                    appendLine("Country: ${countryName(station.country)}")
                    if (station.tags.isNotBlank()) appendLine("Genres: ${station.tags}")
                    if (station.location.isNotBlank()) appendLine("Location: ${station.location}")
                    appendLine("Stream links: ${station.streams.size}")
                    val url = Library.orderedStreams(station).firstOrNull()
                    if (url != null) append("Preferred stream: ").append(url)
                }.trim()
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Station information", details))
                announce("Station information copied", null)
            },
            onCopy = {
                val url = Library.orderedStreams(station).firstOrNull()
                if (url != null) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Station stream URL", url))
                    announce("Stream URL copied", null)
                } else announce("No stream URL is available yet", null)
            },
            onMoveUp = if (inMineSection && arranging) ({ Library.moveInMine(station.id, -1) }) else null,
            onMoveDown = if (inMineSection && arranging) ({ Library.moveInMine(station.id, +1) }) else null,
            modifier = modifier,
        )
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                // Same host-owned app bar on Home, Search, Settings and subpages.
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier.fillMaxWidth().statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                when {
                                    settingsMenu -> when (settingsPage) {
                                        SettingsDestination.MAIN -> Icons.Rounded.Settings
                                        SettingsDestination.PLAYBACK -> Icons.Rounded.GraphicEq
                                        SettingsDestination.ALARM -> Icons.Rounded.Alarm
                                        SettingsDestination.STATISTICS -> Icons.Rounded.BarChart
                                        SettingsDestination.CUSTOM_STATIONS -> Icons.Rounded.AddCircleOutline
                                        SettingsDestination.BACKUP -> Icons.Rounded.Save
                                        SettingsDestination.UPDATES -> Icons.Rounded.SystemUpdate
                                    }
                                    homeTab == RadioDestination.SEARCH -> Icons.Rounded.Search
                                    else -> Icons.Rounded.Home
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                when {
                                    settingsMenu -> settingsPage.title
                                    homeTab == RadioDestination.SEARCH -> "Search"
                                    else -> "Home"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    android.widget.ImageView(ctx).apply {
                                        setImageDrawable(ctx.packageManager.getApplicationIcon(ctx.packageName))
                                        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                                        contentDescription = null
                                    }
                                },
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                "mRadio",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            },
            bottomBar = {
                // Keep the bar and gesture-navigation inset opaque, so station cards never
                // show through the controls on edge-to-edge Android layouts.
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                Column(Modifier.navigationBarsPadding()) {
                    if ((homeTab == RadioDestination.SEARCH || settingsMenu) && current != null) {
                        NowPlayingBar(
                            station = current,
                            player = player,
                            isMine = Library.inMine(current),
                            onOpen = { playerOpen = true },
                            onHeart = { togglePlayerFavourite(current) },
                            onPlayPause = { if (player.failed) retry(current) else playOrPause(current, emptyList()) },
                            onPrevious = { controller?.sendCustomCommand(StationCommands.PREVIOUS, Bundle.EMPTY) },
                            onNext = { controller?.sendCustomCommand(StationCommands.NEXT, Bundle.EMPTY) },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    RadioBottomNavigation(
                        destination = homeTab,
                        settingsSelected = settingsMenu,
                        updateStatus = updateState,
                        onHome = { homeTab = RadioDestination.HOME; query = ""; settingsMenu = false; settingsPage = SettingsDestination.MAIN },
                        onSearch = { homeTab = RadioDestination.SEARCH; settingsMenu = false; settingsPage = SettingsDestination.MAIN },
                        onSettings = { settingsPage = SettingsDestination.MAIN; settingsMenu = true },
                        onExit = onExit,
                    )
                }
                }
            },
        ) { padding ->
            if (settingsMenu) {
                RadioSettings(
                    modifier = Modifier.padding(padding),
                    page = settingsPage,
                    onPageChange = { settingsPage = it },
                    versionDescription = when (val u = updateState) {
                is dev.n2k02.updater.UpdateStatus.Available -> "Update available"
                is dev.n2k02.updater.UpdateStatus.Checking -> "Checking…"
                is dev.n2k02.updater.UpdateStatus.Downloading -> "Downloading…"
                is dev.n2k02.updater.UpdateStatus.Ready, is dev.n2k02.updater.UpdateStatus.NeedsInstallPermission -> "Ready to install"
                is dev.n2k02.updater.UpdateStatus.Current -> "Up to date"
                else -> "Installed"
            },

            onCheckUpdates = {
                LiveUpdater.controller.check(manual = true)
            },
            onDismiss = { settingsMenu = false },
        )
    }
            else LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding,
            ) {
                if (homeTab == RadioDestination.HOME) {
                    item(key = "home-player") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            onClick = { if (current != null) playerOpen = true },
                        ) {
                            Column(Modifier.padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val shown = current ?: offer?.station
                                    if (shown != null) StationBadge(shown, spinning = player.isPlaying, size = 60)
                                    else Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(when {
                                            current != null -> "NOW PLAYING"
                                            offer?.usual == true -> "SUGGESTED FOR NOW"
                                            offer != null -> "LAST PLAYED"
                                            else -> "NOW PLAYING"
                                        },
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.labelSmall)
                                        Text(shown?.name ?: "Choose a station",
                                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (current != null) {
                                            N2K02DashboardStatusChip(
                                                text = if (player.isPlaying && !player.failed && !player.buffering) "Live"
                                                    else statusText(current, player, currentBroken),
                                                tone = when {
                                                    player.failed -> N2K02DashboardTone.ERROR
                                                    player.buffering || player.preparing -> N2K02DashboardTone.WARN
                                                    player.isPlaying -> N2K02DashboardTone.GOOD
                                                    else -> N2K02DashboardTone.NEUTRAL
                                                },
                                                compact = true,
                                            )
                                            if (player.isPlaying && !player.failed && !player.buffering) {
                                                player.title?.takeIf { it.isNotBlank() && it != current.name }?.let {
                                                    Text(it, style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        } else {
                                            Text(
                                                when {
                                                    offer?.usual == true -> "You often play this around now"
                                                    offer != null -> "Tap play to continue"
                                                    else -> "Select a radio below"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (current != null) IconButton(onClick = {
                                        togglePlayerFavourite(current)
                                    }) {
                                        Icon(
                                            if (Library.inMine(current)) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = if (Library.inMine(current)) "Remove ${current.name} from favourites" else "Add ${current.name} to favourites",
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(onClick = { controller?.sendCustomCommand(StationCommands.PREVIOUS, Bundle.EMPTY) },
                                        enabled = current != null) {
                                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous station")
                                    }
                                    FilledIconButton(
                                        onClick = {
                                            if (current != null) {
                                                if (player.failed) retry(current) else playOrPause(current, emptyList())
                                            } else (offer?.station ?: myList.firstOrNull())?.let { playOrPause(it, myList) }
                                        },
                                        modifier = Modifier.size(56.dp),
                                        enabled = controller != null,
                                    ) {
                                        if ((player.buffering || player.preparing) && player.playWhenReady && !player.failed) {
                                            LoadingIndicator(
                                                modifier = Modifier.size(32.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                            )
                                        } else {
                                            Icon(
                                                if (player.playWhenReady) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (player.playWhenReady) "Pause radio" else "Play radio",
                                            )
                                        }
                                    }
                                    IconButton(onClick = { controller?.sendCustomCommand(StationCommands.NEXT, Bundle.EMPTY) },
                                        enabled = current != null) {
                                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next station")
                                    }
                                }
                            }
                        }
                    }
                }

                if (homeTab == RadioDestination.SEARCH) item(key = "station-controls") {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                placeholder = { Text("Find a station") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                trailingIcon = {
                                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(26.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                            )
                        PlaceChips(
                            place = place,
                            onPlace = ::choosePlace,
                            onPickCountry = { pickCountry = true },
                        )
                        Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = { filtersOpen = !filtersOpen }) {
                                    Icon(Icons.Rounded.FilterList, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (filtersOpen) "Hide filters" else "Filter stations")
                                }
                            }
                            AnimatedVisibility(filtersOpen) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                    Text("Genre", style = MaterialTheme.typography.labelMedium)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        (listOf("All genres") + availableGenres).forEach { genre ->
                                            FilterChip(
                                                selected = selectedGenre == genre,
                                                onClick = { selectedGenre = genre; moreShown = PAGE; onlineShown = PAGE },
                                                label = { Text(genre.replaceFirstChar { it.titlecase(Locale.ROOT) }) },
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilterChip(
                                            selected = stationSort == "Name",
                                            onClick = { stationSort = if (stationSort == "Name") "Default" else "Name" },
                                            label = { Text("Sort A–Z", style = MaterialTheme.typography.labelMedium) },
                                        )
                                        FilterChip(
                                            selected = workingOnly,
                                            onClick = { workingOnly = !workingOnly },
                                            label = { Text("Hide unavailable", style = MaterialTheme.typography.labelMedium) },
                                        )
                                        Spacer(Modifier.weight(1f))
                                        TextButton(onClick = {
                                            selectedGenre = "All genres"
                                            stationSort = "Default"
                                            workingOnly = false
                                        }) { Text("Reset") }
                                    }
                                }
                            }
                    }
                }

                if (homeTab == RadioDestination.HOME) {
                    if (recentList.isNotEmpty()) {
                        header("Recently played")
                        item(key = "recently-played") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                items(recentList, key = { "recent-" + it.id }) { station ->
                                    RecentStationItem(station) {
                                        focus.clearFocus()
                                        playOrPause(station, recentList)
                                    }
                                }
                            }
                        }
                    }
                    header(
                        "Favourite Radios",
                        action = if (myList.size > 1) {
                            { TextButton(onClick = { arranging = !arranging }) {
                                Text(if (arranging) "Done" else "Reorder")
                            } }
                        } else null,
                    )
                    if (visibleMine.isEmpty()) message("No favorites yet. Find stations in Search and add them here.")
                    items(visibleMine, key = { "favorites-" + it.id }) {
                        StationItem(it, true, visibleMine, Modifier.animateItem())
                    }
                } else if (query.isBlank()) {
                    header(
                        if (place == Directory.WORLDWIDE) "Popular worldwide" else "More from ${placeName(place)}",
                        expanded = moreOpen,
                    ) { moreOpen = !moreOpen }
                    if (moreOpen) {
                        items(visibleMore.take(moreShown), key = { "more-" + it.id }) { StationItem(it, false, visibleMore, Modifier.animateItem()) }
                        showMore(shown = moreShown, total = visibleMore.size) { moreShown += PAGE }
                        when {
                            discovered != null -> if (visibleMore.isEmpty()) message("No matching stations for these filters.")
                            discoverFailed -> item {
                                RetryMessage("Couldn't reach the station directories for more stations.") { discoverKey++ }
                            }
                            else -> loading()
                        }
                    }
                    if (!moreOpen) {
                        item(key = "stations-collapsed") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("Station suggestions are collapsed",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { moreOpen = true }) { Text("Show stations") }
                            }
                        }
                    }
                    if (hidden.isNotEmpty()) {
                        item(key = "hidden") {
                            TextButton(
                                onClick = { showHidden = true },
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp),
                            ) {
                                Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Removed stations (${hidden.size})")
                            }
                        }
                    }
                } else {
                    if (localResults.isNotEmpty()) {
                        header("Your stations")
                        items(localResults, key = { "q-" + it.id }) { StationItem(it, false, localResults, Modifier.animateItem()) }
                    }
                    header("Online · ${placeName(place)}")
                    val list = onlineResults.orEmpty()
                    items(list.take(onlineShown), key = { "q-new-" + it.id }) { StationItem(it, false, list, Modifier.animateItem()) }
                    showMore(shown = onlineShown, total = list.size) { onlineShown += PAGE }
                    when {
                        searching && (online == null || list.isNotEmpty()) -> loading()
                        onlineResults != null && list.isEmpty() && !searching -> message(
                            if (place == Directory.WORLDWIDE) "No other working stations found."
                            else "No other working stations found in ${placeName(place)}. Try Worldwide.",
                        )
                        searchFailed -> message("Couldn't reach the station directories. Check your connection.")
                        online == null -> loading()
                    }
                }
                item { Spacer(Modifier.size(24.dp)) }
            }
        }

        // The full player, opened from the bar at the bottom.
        AnimatedVisibility(
            visible = playerOpen && current != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            current?.let { station ->
                BackHandler { playerOpen = false }
                FullPlayer(
                    station = station,
                    player = player,
                    isMine = station.id in mine || Library.inMine(station),
                    isBroken = station.id in broken,
                    onCollapse = { playerOpen = false },
                    onQuit = onExit,
                    onHeart = { togglePlayerFavourite(station) },
                    onInfo = { infoFor = station },
                    onPlayPause = { if (player.failed) retry(station) else playOrPause(station, emptyList()) },
                    onPrevious = { controller?.sendCustomCommand(StationCommands.PREVIOUS, Bundle.EMPTY) },
                    onNext = { controller?.sendCustomCommand(StationCommands.NEXT, Bundle.EMPTY) },
                    onSleep = { minutes ->
                        controller?.sendCustomCommand(
                            StationCommands.SLEEP,
                            Bundle().apply { putInt(StationCommands.MINUTES, minutes) },
                        )
                    },
                )
            }
        }
    }



    if (pickCountry) {
        CountryPicker(
            selected = place,
            onPick = { choosePlace(it); pickCountry = false },
            onDismiss = { pickCountry = false },
        )
    }

    infoFor?.let { station ->
        StationInfoDialog(
            station = station,
            isMine = Library.inMine(station),
            failedAt = broken[station.id],
            onRemoveFromMine = { infoFor = null; removeFromMine(station) },
            onRemoveCompletely = { infoFor = null; confirmHideStation = station },
            onTryAgain = { infoFor = null; retry(station) },
            onSelectStream = { url ->
                Library.setPreferredStream(station, url)
                if (player.mediaId == station.id) {
                    val resume = player.isPlaying
                    controller?.setMediaItem(MediaItem.Builder().setMediaId(station.id).build())
                    controller?.prepare()
                    if (resume) controller?.play()
                }
                announce(if (url == null) "Automatic stream selection" else "Preferred stream saved", null)
            },
            onDismiss = { infoFor = null },
        )
    }

    confirmHideStation?.let { station ->
        AlertDialog(
            onDismissRequest = { confirmHideStation = null },
            title = { Text("Remove ${station.name}?") },
            text = {
                Text("This hides the station from lists and search. You can restore it later in Removed stations.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmHideStation = null
                    removeCompletely(station)
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmHideStation = null }) { Text("Cancel") }
            },
        )
    }

    if (showHidden) {
        HiddenStationsDialog(
            hidden = hidden,
            onRestore = { Library.unhide(it) },
            onDismiss = { showHidden = false },
        )
    }
}

/** What the Home player card offers while nothing is loaded. */
private data class StationOffer(val station: Station, val usual: Boolean)

@Composable
private fun RecentStationItem(station: Station, onPlay: () -> Unit) {
    Column(
        modifier = Modifier.width(84.dp).clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Play ${station.name}", onClick = onPlay)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StationBadge(station, spinning = false, size = 56)
        Text(
            station.name,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------- country filter

@Composable
private fun PlaceChips(place: String, onPlace: (String) -> Unit, onPickCountry: () -> Unit) {
    val other = place != Directory.MAURITIUS && place != Directory.WORLDWIDE
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = place == Directory.MAURITIUS,
            onClick = { onPlace(Directory.MAURITIUS) },
            modifier = Modifier.weight(1f),
            label = { Text("Mauritius", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
        )
        FilterChip(
            selected = place == Directory.WORLDWIDE,
            onClick = { onPlace(Directory.WORLDWIDE) },
            modifier = Modifier.weight(1f),
            label = { Text("Worldwide", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
        )
        FilterChip(
            selected = other,
            onClick = onPickCountry,
            modifier = Modifier.weight(1f),
            label = {
                Text(if (other) countryName(place) else "Country",
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium)
            },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(16.dp)) },
        )
    }
}

/** Every country, searchable, in the phone's language. */
@Composable
private fun CountryPicker(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    val all = remember {
        Locale.getISOCountries().map { it to countryName(it) }.sortedBy { it.second.lowercase() }
    }
    val shown = remember(filter) {
        val f = filter.trim()
        if (f.isEmpty()) all else all.filter { it.second.contains(f, ignoreCase = true) || it.first.equals(f, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a country") },
        text = {
            Column {
                TextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Search countries") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(shown, key = { it.first }) { (code, name) ->
                        ListItem(
                            headlineContent = { Text(name) },
                            leadingContent = { Text(flagEmoji(code), style = MaterialTheme.typography.titleLarge) },
                            colors = ListItemDefaults.colors(
                                containerColor = if (code == selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onPick(code) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            TextButton(onClick = { onPick(Directory.MAURITIUS) }) {
                Text("Reset to Mauritius")
            }
        },
    )
}

// ---------------------------------------------------------------- dialogs

/** A station that stopped working: what happened, and what to do about it. */
@Composable
private fun StationInfoDialog(
    station: Station,
    isMine: Boolean,
    failedAt: Long?,
    onRemoveFromMine: () -> Unit,
    onRemoveCompletely: () -> Unit,
    onTryAgain: () -> Unit,
    onSelectStream: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val lastWorked = Library.lastWorked(station.id)
    var selectedStream by remember(station.id) { mutableStateOf(Library.preferredStream(station.id)) }
    val streams = remember(station) { Library.orderedStreams(station) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (failedAt == null) Icons.Rounded.Info else Icons.Rounded.ErrorOutline,
                null,
                tint = if (failedAt == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(if (failedAt == null) station.name else "${station.name} isn't available") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (failedAt != null) {
                    Text("All known streams failed. The station may be off air or have changed its address.")
                } else {
                    Text("Country: ${countryName(station.country)}")
                    if (station.tags.isNotBlank()) Text("Genres: ${station.tags}")
                    if (station.location.isNotBlank()) Text("Location: ${station.location}")
                    Text("Available stream links: ${station.streams.size}")
                }
                failedAt?.let { Text("Failed: ${DateUtils.getRelativeTimeSpanString(it)}", style = MaterialTheme.typography.bodySmall) }
                lastWorked?.let { Text("Last worked: ${DateUtils.getRelativeTimeSpanString(it)}", style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.size(4.dp))
                if (streams.size > 1) {
                    Text("Stream preference", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Choose which known URL to try first. Automatic fallback remains enabled; different URLs may not provide different audio quality.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    var streamMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { streamMenu = true }) {
                            Text(
                                selectedStream?.let { chosen ->
                                    "Preferred · " + (android.net.Uri.parse(chosen).host ?: "Stream")
                                } ?: "Automatic (last working)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DropdownMenu(
                            expanded = streamMenu,
                            onDismissRequest = { streamMenu = false },
                            shape = RoundedCornerShape(22.dp),
                        ) {
                            DropdownMenuItem(
                                text = { Text("Automatic (last working)") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                                onClick = {
                                    streamMenu = false
                                    selectedStream = null
                                    onSelectStream(null)
                                },
                            )
                            streams.forEachIndexed { index, url ->
                                DropdownMenuItem(
                                    text = {
                                        Text("Stream ${index + 1} · " +
                                            (android.net.Uri.parse(url).host ?: "Unknown host"),
                                            maxLines = 1)
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, null) },
                                    onClick = {
                                        streamMenu = false
                                        selectedStream = url
                                        onSelectStream(url)
                                    },
                                )
                            }
                        }
                    }
                }
                if (failedAt != null) {
                    OutlinedButton(onClick = onTryAgain, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Try again")
                    }
                }
                if (isMine) {
                    OutlinedButton(onClick = onRemoveFromMine, modifier = Modifier.fillMaxWidth()) {
                        Text("Remove from Favourite Radios")
                    }
                }
                OutlinedButton(onClick = onRemoveCompletely, modifier = Modifier.fillMaxWidth()) {
                    Text("Remove completely")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun HiddenStationsDialog(hidden: Map<String, String>, onRestore: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Removed stations") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(hidden.entries.sortedBy { it.value.lowercase() }, key = { it.key }) { (key, name) ->
                    ListItem(
                        headlineContent = { Text(name) },
                        trailingContent = { TextButton(onClick = { onRestore(key) }) { Text("Restore") } },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

// ---------------------------------------------------------------- list parts

/**
 * A section title. Pass [expanded] and [onToggle] to make it collapsible: tapping the whole row
 * folds or unfolds the list under it, and the arrow turns to show which.
 */
private fun LazyListScope.header(
    text: String,
    expanded: Boolean? = null,
    action: (@Composable () -> Unit)? = null,
    onToggle: () -> Unit = {},
) = item(key = "h-$text") {
    val collapsible = expanded != null
    val arrow by animateFloatAsState(if (expanded == false) -90f else 0f, label = "header arrow")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (collapsible) Modifier.clickable(onClickLabel = if (expanded == true) "Collapse $text" else "Expand $text", onClick = onToggle) else Modifier)
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).padding(vertical = 5.dp),
        )
        action?.invoke()
        if (collapsible) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded == true) "Collapse $text" else "Expand $text",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.rotate(arrow),
            )
        }
    }
}

/** Stations shown per page in long lists. */
private const val PAGE = 20

/** "Show 20 more · 57 left" button at the end of a long list. */
private fun LazyListScope.showMore(shown: Int, total: Int, onMore: () -> Unit) {
    if (total <= shown) return
    item(key = "more-button-$shown-$total") {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            OutlinedButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) {
                Text("Show ${minOf(PAGE, total - shown)} more  ·  ${total - shown} left")
            }
        }
    }
}

private fun LazyListScope.message(text: String) = item {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LazyListScope.loading() = item {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        LoadingIndicator(Modifier.size(48.dp))
    }
}

@Composable
private fun RetryMessage(text: String, onRetry: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 24.dp, end = 12.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) {
            Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Retry")
        }
    }
}

/**
 * A station: tap to play. On the right:
 * - an info icon when it stopped working,
 * - in Favourite Radios: − to take it out,
 * - elsewhere: the heart (empty = tap to add to Favourite Radios, filled = already there).
 */
/**
 * The station's logo on an expressive Material shape. The shape turns slowly behind the
 * logo while the station plays. Without a logo (or while it loads) the initials show instead.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StationBadge(station: Station, spinning: Boolean, size: Int = 52) {
    val scheme = MaterialTheme.colorScheme
    var logo by remember(station.id) { mutableStateOf(Library.logo(station)) }
    LaunchedEffect(station.id) {
        if (logo == null && Library.shouldLookUpLogo(station)) {
            RadioBrowser.logo(station)?.let {
                Library.saveLogo(station.id, it)
                logo = it
            }
        }
    }
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp))
            .background(if (logo == null) scheme.secondaryContainer else Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials(station.name),
            style = if (size >= 100) MaterialTheme.typography.displayMedium
                else MaterialTheme.typography.titleMedium,
            color = if (logo == null) scheme.onSecondaryContainer else Color(0xFF235A91),
            fontWeight = FontWeight.Bold,
        )
        logo?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding((size / 14).dp),
            )
        }
    }
}

/** Shared playback indicator for Home, favourite rows, mini-player and full player. */
@Composable
internal fun PlaybackStatusDot(playing: Boolean, failed: Boolean) {
    val label = when {
        failed -> "Playback error"
        playing -> "Playing"
        else -> "Paused"
    }
    val color = when {
        failed -> N2K02DashboardTone.ERROR.uiAccent
        playing -> N2K02DashboardTone.GOOD.uiAccent
        else -> N2K02DashboardTone.WARN.uiAccent
    }
    // Only animate during active playback, and honor Android's reduced-motion setting.
    val animationsEnabled = android.provider.Settings.Global.getFloat(
        LocalContext.current.contentResolver,
        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) > 0f
    if (playing && !failed && animationsEnabled) {
        val pulse = rememberInfiniteTransition(label = "Playback status pulse")
        val scale by pulse.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "Status dot scale",
        )
        val opacity by pulse.animateFloat(
            initialValue = 0.7f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "Status dot opacity",
        )
        Box(
            Modifier.size(9.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = opacity
                }
                .background(color, CircleShape)
                .semantics { contentDescription = label },
        )
    } else {
        Box(
            Modifier.size(9.dp)
                .background(color, CircleShape)
                .semantics { contentDescription = label },
        )
    }
}

private fun statusText(station: Station, player: PlayerUi, broken: Boolean): String = when {
    player.failed && broken -> "Not available right now"
    player.failed -> "Can't reach this station right now"
    player.buffering -> "Connecting…"
    player.isPlaying -> player.title?.takeIf { it.isNotBlank() && it != station.name } ?: "Live"
    else -> "Paused"
}

/** The bar at the bottom: tap it to open the full player. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NowPlayingBar(
    station: Station,
    player: PlayerUi,
    isMine: Boolean,
    onOpen: () -> Unit,
    onHeart: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val broken by Library.broken.collectAsState()
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(26.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        ),
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        ) {
            StationBadge(station, spinning = player.isPlaying, size = 44)
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    station.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlaybackStatusDot(playing = player.isPlaying, failed = player.failed)
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.animation.AnimatedContent(
                        targetState = statusText(station, player, station.id in broken),
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "Playback status",
                        modifier = Modifier.weight(1f),
                    ) { status ->
                        Text(
                            status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (player.failed) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (!isMine) {
                IconButton(onClick = onHeart) {
                    Icon(Icons.Rounded.FavoriteBorder, contentDescription = "Add to Favourite Radios")
                }
            } else {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous station")
                }
            }
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(52.dp)) {
                    if ((player.buffering || player.preparing) && player.playWhenReady && !player.failed) {
                        LoadingIndicator(
                                                modifier = Modifier.size(32.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                            )
                    } else {
                        Icon(
                            when {
                                player.failed -> Icons.Rounded.Refresh
                                player.playWhenReady -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = when {
                                player.failed -> "Try again"
                                player.playWhenReady -> "Pause radio"
                                else -> "Play radio"
                            },
                        )
                    }
                }
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next station")
            }
        }
    }
}

// ---------------------------------------------------------------- full player

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FullPlayer(
    station: Station,
    player: PlayerUi,
    isMine: Boolean,
    isBroken: Boolean,
    onCollapse: () -> Unit,
    onQuit: () -> Unit,
    onHeart: () -> Unit,
    onInfo: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSleep: (Int) -> Unit,
) {
    val audio by Library.audio.collectAsState()
    var detailsExpanded by rememberSaveable(station.id) { mutableStateOf(false) }
    val sleepAt by Library.sleepAt.collectAsState()
    val info by produceState<Directory.Info?>(null, station.id) {
        if (!station.id.startsWith("external:")) value = Directory.info(station)
    }
    val since = remember(station.id) { System.currentTimeMillis() }
    // Tick only while a sleep countdown exists, avoiding idle UI wake-ups.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleepAt) {
        if (sleepAt != null) {
            while (true) {
                now = System.currentTimeMillis()
                delay(15_000)
            }
        }
    }
    val uri = LocalUriHandler.current

    // Swipe down to minimise: pulling down while the page is at its top drags the whole card.
    // Let go past 140 dp, or flick it down, and it closes; otherwise it springs back.
    val closeAt = with(LocalDensity.current) { 140.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val swipeToClose = remember(closeAt) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Pushing the card back up shrinks the pull first, before the page scrolls.
                if (drag > 0f && available.y < 0f) {
                    val used = maxOf(available.y, -drag)
                    drag += used
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // What the page couldn't scroll (already at the top) pulls the card down.
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    drag += available.y
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag <= 0f) return Velocity.Zero
                if (drag > closeAt || available.y > 1800f) {
                    onCollapse()
                } else {
                    animate(drag, 0f) { value, _ -> drag = value }
                }
                return available
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(swipeToClose)
            .graphicsLayer { translationY = drag },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            // Top: collapse back to the small bar.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Make smaller")
                }
                Text(
                    "Now playing",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = onHeart) {
                    Icon(
                        if (isMine) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isMine) "Remove from favourites" else "Save to favourites",
                    )
                }
                FilledTonalIconButton(onClick = onQuit) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Quit radio")
                }
            }

            // Keep the artwork visually grouped, without adding animation work when paused.
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StationBadge(station, spinning = player.isPlaying, size = 220)
                }
            }
            Text(
                station.name,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).padding(top = 16.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            ) {
                PlaybackStatusDot(playing = player.isPlaying, failed = player.failed)
                Spacer(Modifier.width(8.dp))
                Text(
                    statusText(station, player, isBroken),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (player.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            if (player.failed) {
                TextButton(onClick = onInfo, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Rounded.Info, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("What can I do?")
                }
            }

            // Controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            ) {
                FilledTonalIconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous station")
                }
                Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                    FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(84.dp)) {
                        if ((player.buffering || player.preparing) && player.playWhenReady && !player.failed) {
                            LoadingIndicator(
                                modifier = Modifier.size(48.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                when {
                                    player.failed -> Icons.Rounded.Refresh
                                    player.playWhenReady -> Icons.Rounded.Pause
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = when {
                                    player.failed -> "Try again"
                                    player.playWhenReady -> "Pause radio"
                                    else -> "Play radio"
                                },
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                }
                FilledTonalIconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next station")
                }
            }

            // Volume
            VolumeRow(Modifier.padding(bottom = 12.dp))

            // Sleep timer: lined up with the volume row (icon in the same column as "−", buttons
            // between), and the time left on its own line underneath.
            var chosen by rememberSaveable { mutableIntStateOf(0) }
            LaunchedEffect(sleepAt) { if (sleepAt == null) chosen = 0 }
            val left = sleepAt?.let { ((it - now) / 60_000L + 1).coerceAtLeast(1) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = if (left != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val short = maxWidth < 290.dp
                        val options = listOf(15, 30, 60, 90)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            options.forEachIndexed { i, m ->
                                SegmentedButton(
                                    selected = left != null && chosen == m,
                                    onClick = {
                                        if (left != null && chosen == m) {
                                            onSleep(0)
                                            chosen = 0
                                        } else {
                                            onSleep(m)
                                            chosen = m
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                                    icon = {},
                                    label = { Text(if (short) "$m" else "$m min", maxLines = 1, softWrap = false) },
                                )
                            }
                        }
                    }
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (left != null) {
                            IconButton(onClick = { onSleep(0); chosen = 0 }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel the sleep timer")
                            }
                        }
                    }
                }
                Text(
                    if (left != null) "Radio stops in $left min" else "Sleep timer",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (left != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            // Keep the player focused on playback; reveal metadata only on demand.
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Station details", style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold)
                            Text(
                                listOfNotNull(
                                    (info?.country?.takeIf { it.length == 2 }
                                        ?: station.country.takeIf { it.length == 2 })?.let { countryName(it) },
                                    soundQuality(audio, info).takeIf { it != "Shown once the stream plays" },
                                ).joinToString(" · ").ifBlank { "Country, audio and stream information" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { detailsExpanded = !detailsExpanded }) {
                            Text(if (detailsExpanded) "Less" else "More")
                            Icon(
                                if (detailsExpanded) Icons.Rounded.KeyboardArrowUp
                                else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    AnimatedVisibility(visible = detailsExpanded) {
                        Column {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    val i = info
                    val country = i?.country?.takeIf { it.length == 2 } ?: station.country.takeIf { it.length == 2 }
                    country?.let { DetailRow(Icons.Rounded.Public, "Country", "${flagEmoji(it)}  ${countryName(it)}") }
                    (i?.location?.ifBlank { null } ?: station.location.ifBlank { null })
                        ?.let { DetailRow(Icons.Rounded.LocationOn, "Location", it) }
                    i?.frequency?.ifBlank { null }?.let { DetailRow(null, "Frequency", it) }
                    DetailRow(null, "Sound quality", soundQuality(audio, i))
                    audio?.host?.let { DetailRow(null, "Stream from", it) }
                    i?.genres?.ifEmpty { null }?.let { DetailRow(null, "Genres", it.take(6).joinToString(", ")) }
                    i?.language?.ifBlank { null }?.let { DetailRow(Icons.Rounded.Language, "Language", it) }
                    DetailRow(null, "On air", "Live stream · the directories don't list programme times")
                    if (player.isPlaying) {
                        DetailRow(null, "Listening since", DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(since)))
                    }
                    Library.lastWorked(station.id)?.let {
                        DetailRow(null, "Last worked", DateUtils.getRelativeTimeSpanString(it, now, DateUtils.MINUTE_IN_MILLIS).toString())
                    }
                    i?.slogan?.ifBlank { null }?.let { DetailRow(null, "Slogan", it) }
                    if (i == null && !station.id.startsWith("external:")) {
                        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                            LoadingIndicator(Modifier.size(36.dp))
                        }
                    }
                    i?.website?.ifBlank { null }?.let { site ->
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        TextButton(
                            onClick = { runCatching { uri.openUri(site) } },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) { Text("Open the station's website") }
                    }
            info?.description?.ifBlank { null }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
                        }
                    }
                }
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

/** "AAC · 128 kbps · 44.1 kHz · stereo", from the stream itself, else from the directory. */
private fun soundQuality(a: AudioInfo?, i: Directory.Info?): String {
    val parts = mutableListOf<String>()
    (a?.codec ?: i?.listedCodec?.ifBlank { null })?.let { parts += it }
    (a?.bitrateKbps ?: i?.listedBitrate)?.let { parts += "$it kbps" }
    a?.sampleRateHz?.let { parts += String.format(Locale.getDefault(), "%.1f kHz", it / 1000.0).replace(".0 ", " ") }
    a?.channels?.let { parts += if (it == 1) "mono" else if (it == 2) "stereo" else "$it channels" }
    val quality = when (val kbps = a?.bitrateKbps ?: i?.listedBitrate) {
        null -> null
        in 0..63 -> "basic"
        in 64..127 -> "good"
        in 128..191 -> "very good"
        else -> "excellent"
    }
    if (parts.isEmpty()) return "Shown once the stream plays"
    return parts.joinToString(" · ") + (quality?.let { " ($it)" } ?: "")
}

@Composable
private fun DetailRow(icon: ImageVector?, label: String, value: String) {
    ListItem(
        overlineContent = { Text(label) },
        headlineContent = { Text(value) },
        leadingContent = icon?.let { { Icon(it, null, tint = MaterialTheme.colorScheme.primary) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
