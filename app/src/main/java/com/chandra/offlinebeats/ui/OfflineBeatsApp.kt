package com.chandra.offlinebeats.ui

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.Settings as SettingsIcon
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.chandra.offlinebeats.ui.theme.Brand
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.R
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chandra.offlinebeats.data.SongGroup

private val audioPermission =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private val requestedPermissions =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private enum class Stage { Splash, Welcome, GetIn, Profile, Main }

@Composable
fun OfflineBeatsApp(vm: MusicViewModel = viewModel()) {
    val onboarded by vm.onboarded.collectAsStateWithLifecycle()
    var stage by rememberSaveable { mutableStateOf(Stage.Splash) }

    when (stage) {
        Stage.Splash -> SplashScreen { stage = if (onboarded) Stage.Main else Stage.Welcome }
        Stage.Welcome -> IntroScreen(vm) { stage = Stage.GetIn }
        Stage.GetIn -> {
            BackHandler { stage = Stage.Welcome }
            GetInScreen(
                onBack = { stage = Stage.Welcome },
                onGuest = { vm.finishOnboarding(""); stage = Stage.Main },
                onCreateProfile = { stage = Stage.Profile },
            )
        }
        Stage.Profile -> {
            BackHandler { stage = Stage.GetIn }
            ProfileSetupScreen(
                onBack = { stage = Stage.GetIn },
                onDone = { vm.finishOnboarding(it); stage = Stage.Main },
            )
        }
        Stage.Main -> PermissionGate(vm)
    }
}

@Composable
private fun PermissionGate(vm: MusicViewModel) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED)
    }
    var denials by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result[audioPermission] == true
        if (!granted) denials++
    }
    val hasScanned by vm.hasScanned.collectAsStateWithLifecycle()

    LaunchedEffect(granted) {
        if (granted && !hasScanned) vm.scanLibrary()
    }

    if (granted) {
        MainScreen(vm)
    } else {
        PermissionScreen(
            showSettings = denials >= 2,
            onGrant = { launcher.launch(requestedPermissions) },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            },
        )
    }
}

private val Tab.label: String get() = name
private val Tab.icon: ImageVector
    get() = when (this) {
        Tab.Home -> Icons.Outlined.Home
        Tab.Explore -> Icons.Outlined.Search
        Tab.Library -> Icons.Outlined.Folder
    }

@Composable
private fun MainScreen(vm: MusicViewModel) {
    val player by vm.player.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val shows by vm.shows.collectAsStateWithLifecycle()
    val liked by vm.liked.collectAsStateWithLifecycle()
    val hasScanned by vm.hasScanned.collectAsStateWithLifecycle()
    val scanning by vm.isScanning.collectAsStateWithLifecycle()
    val current = remember(player.currentSongId, songs, shows) { vm.songById(player.currentSongId) }

    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val selectTab: (Tab) -> Unit = { tab = it }
    val stack = remember { mutableStateListOf<Route>() }
    val importState by vm.importState.collectAsStateWithLifecycle()
    // A songpack opened from another app (or the picker) shows its import screen on top.
    val importOpening = importState is ImportState.Reading || importState is ImportState.Ready
    LaunchedEffect(importOpening) {
        if (importOpening && stack.lastOrNull() != Route.Import) stack.add(Route.Import)
    }
    // Tapping the Enhancer notification opens its dashboard.
    val openEnhancer by vm.openEnhancer.collectAsStateWithLifecycle()
    LaunchedEffect(openEnhancer) {
        if (openEnhancer) {
            if (stack.lastOrNull() != Route.Enhancer) stack.add(Route.Enhancer)
            vm.requestEnhancer(false)
        }
    }
    val nav = remember {
        object : Navigator {
            private var lastPush = 0L

            override fun push(route: Route) {
                // A second tap on a slow phone must not open the same screen twice.
                val now = android.os.SystemClock.elapsedRealtime()
                if (stack.lastOrNull() == route && now - lastPush < 800) return
                lastPush = now
                stack.add(route)
            }

            override fun back() {
                if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            }

            override fun openInShell(route: Route) {
                stack.removeAll { it.fullScreen }
                stack.add(route)
            }

            override fun switchTab(tab: Tab) {
                stack.clear()
                selectTab(tab)
            }
        }
    }

    BackHandler(enabled = stack.isNotEmpty()) { nav.back() }
    BackHandler(enabled = stack.isEmpty() && tab != Tab.Home) { tab = Tab.Home }

    val shellRoute = stack.lastOrNull { !it.fullScreen }
    val overlay = stack.lastOrNull()?.takeIf { it.fullScreen }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column {
                    if (current != null) {
                        MiniPlayer(
                            song = current,
                            state = player,
                            liked = current.id in liked,
                            onOpen = { nav.push(Route.NowPlaying) },
                            onPlayPause = vm::togglePlayPause,
                            onToggleLike = { vm.toggleLike(current) },
                        )
                    }
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Tab.entries.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t && shellRoute == null,
                                onClick = { nav.switchTab(t) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when {
                    !hasScanned || (scanning && songs.isEmpty() && shows.isEmpty()) -> CenterMessage {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.core_scanning), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    songs.isEmpty() && shows.isEmpty() && shellRoute == null -> EmptyLibrary(vm, nav)

                    shellRoute != null -> ShellRoute(vm, nav, shellRoute, player)

                    tab == Tab.Home -> HomeScreen(vm, nav)
                    tab == Tab.Explore -> ExploreScreen(vm, nav)
                    else -> LibraryScreen(vm, nav, player.currentSongId, player.isPlaying)
                }
            }
        }

        AnimatedContent(
            targetState = overlay,
            transitionSpec = { slideInVertically { it } togetherWith slideOutVertically { it } },
            label = "overlay",
        ) { route ->
            if (route != null) {
                // The player paints its own background so the screen below shows while it's swiped down.
                val bg = if (route == Route.NowPlaying) Modifier else Modifier.background(MaterialTheme.colorScheme.background)
                Box(Modifier.fillMaxSize().then(bg)) {
                    Overlay(vm, nav, route, player, current, current != null && current.id in liked)
                }
            }
        }
        NoticeSnackbar(vm, Modifier.align(Alignment.BottomCenter).padding(bottom = 150.dp))
    }
}

/** Short messages such as "will be hidden after this song", with Undo. */
@Composable
private fun NoticeSnackbar(vm: MusicViewModel, modifier: Modifier) {
    val notice by vm.notice.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    val undo = stringResource(R.string.player_undo)
    LaunchedEffect(notice) {
        val text = notice ?: return@LaunchedEffect
        val result = host.showSnackbar(text, actionLabel = undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) vm.cancelPendingHide() else vm.clearNotice()
    }
    SnackbarHost(host, modifier.safeDrawingPadding())
}

/** Screens shown inside the shell (bottom bar and mini player stay visible). */
@Composable
private fun ShellRoute(vm: MusicViewModel, nav: Navigator, route: Route, player: PlayerUiState) {
    when (route) {
        is Route.Group -> {
            val group = liveGroup(vm, route.group)
            GroupDetailScreen(
                group = group,
                nav = nav,
                currentSongId = player.currentSongId,
                isPlaying = player.isPlaying,
                onPlay = vm::playGroup,
                onShuffle = { vm.shuffle(it.songs, it) },
                emptyText = if (group.key == "liked") stringResource(R.string.core_liked_empty) else stringResource(R.string.core_nothing_here),
            )
        }
        is Route.PlaylistDetail -> PlaylistDetailScreen(vm, nav, route.id, player.currentSongId, player.isPlaying)
        is Route.FolderDetail -> FolderDetailScreen(vm, nav, route.id)
        Route.Search -> SearchScreen(vm, nav, player.currentSongId, player.isPlaying)
        Route.DeviceFolders -> {
            val folders by vm.deviceFolders.collectAsStateWithLifecycle()
            GroupListScreen(stringResource(R.string.core_device_folders), folders, folderStyle = true, nav = nav, empty = stringResource(R.string.core_no_folders))
        }
        Route.Podcasts -> {
            val shows by vm.shows.collectAsStateWithLifecycle()
            GroupListScreen(
                stringResource(R.string.core_podcasts_shows), shows, folderStyle = false, nav = nav,
                empty = stringResource(R.string.core_no_podcasts),
            )
        }
        else -> Unit
    }
}

/** Keeps a pushed group in sync with the library (e.g. liking songs updates "Liked Songs"). */
@Composable
private fun liveGroup(vm: MusicViewModel, group: SongGroup): SongGroup {
    val liked by vm.likedGroup.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val shows by vm.shows.collectAsStateWithLifecycle()
    val folders by vm.deviceFolders.collectAsStateWithLifecycle()
    val most by vm.mostPlayed.collectAsStateWithLifecycle()
    val key = group.key
    return when {
        key == "liked" -> liked
        key == "most" -> most
        key.startsWith("album:") -> albums.firstOrNull { it.key == key }
        key.startsWith("artist:") -> artists.firstOrNull { it.key == key }
        key.startsWith("genre:") -> genres.firstOrNull { it.key == key }
        key.startsWith("show:") -> shows.firstOrNull { it.key == key }
        key.startsWith("folder:") -> folders.firstOrNull { it.key == key }
        else -> null
    } ?: group
}

/** Full-screen pages that cover the bottom bar. */
@Composable
private fun Overlay(
    vm: MusicViewModel,
    nav: Navigator,
    route: Route,
    player: PlayerUiState,
    current: com.chandra.offlinebeats.data.Song?,
    currentLiked: Boolean,
) {
    when (route) {
        Route.NowPlaying -> {
            if (current != null) NowPlayingScreen(vm, nav, current, player, currentLiked)
            else LaunchedEffect(Unit) { nav.back() }
        }
        Route.Queue -> QueueScreen(vm, nav)
        is Route.SongMenu -> SongMenuScreen(vm, nav, route.songId, route.playlistId)
        is Route.SongInfo -> SongInfoScreen(vm, nav, route.songId)
        Route.SleepTimer -> SleepTimerScreen(vm, nav)
        Route.PlaybackSpeed -> PlaybackSpeedScreen(vm, nav)
        Route.CarMode -> CarModeScreen(vm, nav)
        is Route.EditSongInfo -> EditSongInfoScreen(vm, nav, route.songId)
        is Route.ReorderPlaylist -> ReorderPlaylistScreen(vm, nav, route.playlistId)
        is Route.AddToPlaylist -> AddToPlaylistScreen(vm, nav, route.songIds)
        is Route.PickSongs -> PickSongsScreen(vm, nav, route.playlistId)
        Route.Stats -> StatsScreen(vm, nav)
        Route.Equalizer -> EqualizerScreen(nav)
        Route.Settings -> SettingsScreen(vm, nav)
        is Route.Export -> ExportScreen(vm, nav, route.songIds, route.playlistIds, route.sendNearby, route.sendHotspot)
        Route.Import -> ImportScreen(vm, nav)
        is Route.QrShare -> QrShareScreen(vm, nav, route.songId, route.playlistId)
        Route.QrScan -> QrScanScreen(vm, nav)
        Route.NearbySend -> NearbySendScreen(vm, nav)
        Route.HotspotSend -> HotspotSendScreen(vm, nav)
        is Route.HotspotReceive -> HotspotReceiveScreen(vm, nav, route.code)
        is Route.Legal -> LegalScreen(nav, route.doc)
        Route.Licences -> LicencesScreen(nav)
        Route.Enhancer -> EnhancerScreen(vm, nav)
        Route.EnhancerPick -> EnhancerPickScreen(vm, nav)
        is Route.EnhancerSong -> EnhancerSongScreen(vm, nav, route.songId)
        Route.EnhancerSettings -> EnhancerSettingsScreen(vm, nav)
        is Route.NearbyReceive -> NearbyReceiveScreen(vm, nav, route.invite)
        is Route.EditLyrics -> EditLyricsScreen(vm, nav, route.songId)
        is Route.LyricImage -> LyricImageScreen(vm, nav, route.songId)
        Route.Language -> LanguageScreen(vm, nav)
        Route.HiddenSongs -> HiddenSongsScreen(vm, nav)
        else -> Unit
    }
}

/**
 * No songs yet. Besides copying files and rescanning, a new user can get music from someone else:
 * receive from a nearby phone (scan their QR code) or open a Songpack file. Settings stay reachable.
 */
@Composable
private fun EmptyLibrary(vm: MusicViewModel, nav: Navigator) {
    val scheme = MaterialTheme.colorScheme
    val importState by vm.importState.collectAsStateWithLifecycle()
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.openPack(uri) }
    Box(Modifier.fillMaxSize()) {
        IconButton(onClick = { nav.push(Route.Settings) }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            Icon(Icons.Rounded.SettingsIcon, stringResource(R.string.player_settings), tint = scheme.onSurfaceVariant)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // A pack received earlier (e.g. the app was closed before importing) is offered here too.
            ReceivedPacksBanner(vm)
            Icon(Icons.Rounded.LibraryMusic, null, modifier = Modifier.size(64.dp), tint = scheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.core_no_music_title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.core_no_music_body), textAlign = TextAlign.Center, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = vm::scanLibrary) { Text(stringResource(R.string.core_rescan)) }

            Spacer(Modifier.height(32.dp))
            Text(
                stringResource(R.string.core_empty_get_music), style = MaterialTheme.typography.labelLarge,
                color = scheme.primary, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            EmptyAction(Icons.Rounded.QrCodeScanner, stringResource(R.string.nx_receive_qr), stringResource(R.string.core_empty_receive_desc)) {
                nav.push(Route.QrScan)
            }
            Spacer(Modifier.height(10.dp))
            EmptyAction(Icons.Rounded.FileOpen, stringResource(R.string.core_empty_import), stringResource(R.string.core_empty_import_desc)) {
                if (importState is ImportState.Idle) pickPack.launch(arrayOf("*/*")) else nav.push(Route.Import)
            }
        }
    }
}

@Composable
private fun EmptyAction(icon: ImageVector, title: String, desc: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = scheme.primary, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionScreen(showSettings: Boolean, onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(
            Modifier
                .safeDrawingPadding()
                .padding(horizontal = 28.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(140.dp)
                    .background(Brand.colors.logoTile, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { LogoMark(Modifier.size(110.dp)) }
            Spacer(Modifier.height(28.dp))
            Text(stringResource(R.string.core_perm_title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.core_perm_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(36.dp))
            if (showSettings) {
                TealButton(stringResource(R.string.core_open_settings), onOpenSettings)
                TextButton(onClick = onGrant) { Text(stringResource(R.string.core_try_again)) }
            } else {
                TealButton(stringResource(R.string.core_allow_access), onGrant)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.core_perm_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
