package org.sonora.app.ui

import android.Manifest
import androidx.compose.foundation.shape.RoundedCornerShape
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import kotlinx.coroutines.launch
import org.sonora.app.NavigationRequest
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.AndroidOperation
import org.sonora.app.core.AndroidOperations
import org.sonora.app.core.LocalAudioPermission
import org.sonora.app.core.model.Pin
import org.sonora.app.core.model.Playlist
import org.sonora.app.core.model.Station
import org.sonora.app.core.model.StationDraft
import org.sonora.app.core.readStationList
import org.sonora.app.playback.PlaybackRepeatMode
import org.sonora.app.playback.PlaybackViewModel
import org.sonora.app.playback.QueueMoveDirection
import org.sonora.app.ui.account.YouTubeSignInActivity
import org.sonora.app.ui.components.AddToPlaylistSheet
import org.sonora.app.ui.components.ImmersiveSystemBars
import org.sonora.app.ui.components.KeepScreenAwake
import org.sonora.app.ui.components.NameDialog
import org.sonora.app.ui.components.NowPlayingBar
import org.sonora.app.ui.components.QueueSheet
import org.sonora.app.ui.browse.BrowseScreen
import org.sonora.app.ui.browse.BrowseViewModel
import org.sonora.app.ui.browse.GenreScreen
import org.sonora.app.ui.browse.GenreViewModel
import org.sonora.app.ui.detail.CommentMessage
import org.sonora.app.ui.detail.DetailScreen
import org.sonora.app.ui.detail.DetailViewModel
import org.sonora.app.ui.downloads.DownloadActions
import org.sonora.app.ui.downloads.DownloadsScreen
import org.sonora.app.ui.downloads.DownloadsViewModel
import org.sonora.app.ui.home.HomeScreen
import org.sonora.app.ui.home.HomeViewModel
import org.sonora.app.ui.history.HistoryMessage
import org.sonora.app.ui.history.HistoryScreen
import org.sonora.app.ui.history.HistoryViewModel
import org.sonora.app.ui.history.historyMessageResource
import org.sonora.app.ui.library.FolderScreen
import org.sonora.app.ui.library.LibraryActionsViewModel
import org.sonora.app.ui.library.LibraryMessage
import org.sonora.app.ui.library.LibraryScreen
import org.sonora.app.ui.library.MoveToFolderSheet
import org.sonora.app.ui.library.findFolder
import org.sonora.app.ui.library.folderPaths
import org.sonora.app.ui.library.libraryMessageResource
import org.sonora.app.ui.library.moveTargets
import org.sonora.app.ui.lyrics.LyricsScreen
import org.sonora.app.ui.lyrics.LyricsViewModel
import org.sonora.app.ui.navigation.AppDestination
import org.sonora.app.ui.navigation.BrowseKind
import org.sonora.app.ui.navigation.DetailKind
import org.sonora.app.ui.navigation.SonoraRoutes
import org.sonora.app.ui.nowplaying.NowPlayingScreen
import org.sonora.app.ui.pins.PinActionsViewModel
import org.sonora.app.ui.pins.PinMessage
import org.sonora.app.ui.pins.PinsScreen
import org.sonora.app.ui.playlists.ImportResult
import org.sonora.app.ui.playlists.LocalPlaylistScreen
import org.sonora.app.ui.playlists.PlaylistImportScreen
import org.sonora.app.ui.playlists.PlaylistImportViewModel
import org.sonora.app.ui.profile.UserProfileScreen
import org.sonora.app.ui.profile.UserProfileViewModel
import org.sonora.app.ui.releases.NewReleasesScreen
import org.sonora.app.ui.releases.NewReleasesViewModel
import org.sonora.app.ui.remote.RemoteDevicesScreen
import org.sonora.app.ui.remote.RemoteViewModel
import org.sonora.app.ui.reposts.RepostMessage
import org.sonora.app.ui.reposts.RepostsViewModel
import org.sonora.app.ui.search.SearchScreen
import org.sonora.app.ui.search.SearchViewModel
import org.sonora.app.ui.sessions.SessionsScreen
import org.sonora.app.ui.sessions.SessionsViewModel
import org.sonora.app.ui.settings.SettingsScreen
import org.sonora.app.ui.settings.SettingsViewModel
import org.sonora.app.ui.smartplaylist.SmartPlaylistMessage
import org.sonora.app.ui.smartplaylist.SmartPlaylistScreen
import org.sonora.app.ui.smartplaylist.SmartPlaylistViewModel
import org.sonora.app.ui.smartplaylist.freshCondition
import org.sonora.app.ui.smartplaylist.smartPlaylistMessageResource
import org.sonora.app.ui.stations.StationEditorDialog
import org.sonora.app.ui.stations.StationMessage
import org.sonora.app.ui.stations.StationsScreen
import org.sonora.app.ui.stations.StationsViewModel
import org.sonora.app.ui.components.ResonanceIcons
import org.sonora.app.ui.components.UpdateAvailableDialog
import org.sonora.app.ui.theme.Resonance
import org.sonora.app.ui.theme.ResonanceTransitions
import org.sonora.app.ui.theme.rememberCoverPalette

/** The responsive Material 3 shell and its navigation graph. */
@Composable
fun SonoraApp(navigationRequest: NavigationRequest? = null) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val application = context.applicationContext as SonoraApplication
    val coreClient = application.coreClient
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val playbackViewModel: PlaybackViewModel = viewModel()
    val playbackState by playbackViewModel.state.collectAsStateWithLifecycle()
    val libraryActionsViewModel: LibraryActionsViewModel = viewModel()
    val pickerTrack by libraryActionsViewModel.pickerTrack.collectAsStateWithLifecycle()
    val playlists by libraryActionsViewModel.playlists.collectAsStateWithLifecycle()
    val libraryState by libraryActionsViewModel.state.collectAsStateWithLifecycle()
    val pinActionsViewModel: PinActionsViewModel = viewModel()
    val pins by pinActionsViewModel.pins.collectAsStateWithLifecycle()
    val repostsViewModel: RepostsViewModel = viewModel()
    val historyViewModel: HistoryViewModel = viewModel()
    val stationsViewModel: StationsViewModel = viewModel()
    val smartPlaylistViewModel: SmartPlaylistViewModel = viewModel()
    val downloadsViewModel: DownloadsViewModel = viewModel()
    val downloadsState by downloadsViewModel.state.collectAsStateWithLifecycle()
    val downloadedTrackIds by downloadsViewModel.downloadedTrackIds.collectAsStateWithLifecycle()
    val runningTrackIds by downloadsViewModel.runningTrackIds.collectAsStateWithLifecycle()
    val browseViewModel: BrowseViewModel = viewModel()
    val browseState by browseViewModel.state.collectAsStateWithLifecycle()
    val playlistImportViewModel: PlaylistImportViewModel = viewModel()
    val localPlaylists by application.localPlaylistStore.playlists.collectAsStateWithLifecycle()
    val appScope = rememberCoroutineScope()
    val session by coreClient.session.collectAsStateWithLifecycle()
    val settings by application.appSettings.state.collectAsStateWithLifecycle()
    val savedTrackIds = remember(libraryState.library) {
        libraryState.library?.tracks?.mapNotNull { it.id }?.toSet().orEmpty()
    }
    val localLikedIds = remember(localPlaylists) {
        localPlaylists.firstOrNull {
            it.id == org.sonora.app.core.LocalPlaylistStore.LIKED_PLAYLIST_ID
        }?.tracks?.mapNotNull { it.id }?.toSet().orEmpty()
    }
    val isSignedIn = session?.authenticated == true
    val effectiveSavedTrackIds = if (isSignedIn) savedTrackIds else localLikedIds
    val likedSongsTitle = stringResource(R.string.local_liked_songs_title)
    val likedAddedMessage = stringResource(R.string.local_liked_added)
    val likedRemovedMessage = stringResource(R.string.local_liked_removed)
    val toggleTrackFavorite: (org.sonora.app.core.model.Track) -> Unit = { track ->
        val id = track.id
        if (id != null) {
            if (isSignedIn) {
                libraryActionsViewModel.setTrackSaved(id, id !in savedTrackIds, track.name)
            } else {
                val liked = application.localPlaylistStore.toggleLiked(track, likedSongsTitle)
                appScope.launch {
                    snackbarHostState.showSnackbar(if (liked) likedAddedMessage else likedRemovedMessage)
                }
            }
        }
    }
    // The pinned rows are told apart by their kind, since a playlist and a release may
    // share an id.
    val pinnedAlbumIds = remember(pins) {
        pins.filter { it.isAlbum }.mapTo(mutableSetOf()) { it.id }
    }
    val pinnedArtistIds = remember(pins) {
        pins.filter { it.isArtist }.mapTo(mutableSetOf()) { it.id }
    }
    val pinnedPlaylistIds = remember(pins) {
        pins.filter { it.isPlaylist }.mapTo(mutableSetOf()) { it.id }
    }
    val pinnedSongIds = remember(pins) {
        pins.filter { it.isSong }.mapTo(mutableSetOf()) { it.id }
    }
    val activeSession = session
    // The app keeps the songs itself, so every provider that hands its audio over can be
    // downloaded from. One that will not hand it over is refused rather than unlocked.
    val canDownload = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.DOWNLOADS)
    // The songs the account in use has on the device, and the ones on their way, so every
    // screen says the same about a song that can be downloaded.
    val runningProgress = remember(downloadsState.running) {
        buildMap {
            for (item in downloadsState.running) {
                val fraction = item.fraction ?: continue
                put(item.trackId, fraction)
            }
        }
    }
    val downloadActions = remember(downloadedTrackIds, runningTrackIds, runningProgress, canDownload) {
        if (!canDownload && downloadedTrackIds.isEmpty() && runningTrackIds.isEmpty()) {
            null
        } else {
            DownloadActions(
                downloadedTrackIds = downloadedTrackIds,
                runningTrackIds = runningTrackIds,
                runningProgress = runningProgress,
                onToggle = { track -> downloadsViewModel.toggle(track) },
            )
        }
    }
    val canStartRadio = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.RADIO)
    val canStartCollectionRadio = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.COLLECTION_RADIO)
    // The page of what the provider's editors picked is only there when the provider keeps
    // one, so the browse page names it only then.
    val hasEditorsPicks = activeSession?.providerCapabilities
        ?.any { it.key == "editors_picks" } == true
    val hasNewReleases = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.NEW_RELEASES)
    val canRepost = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.REPOSTS)
    val canIsrcLookup = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.ISRC_LOOKUP)
    val repostedIds by repostsViewModel.repostedIds.collectAsStateWithLifecycle()
    var isrcQuery by remember { mutableStateOf<String?>(null) }
    var isrcResults by remember { mutableStateOf<List<org.sonora.app.core.model.Track>>(emptyList()) }
    var isrcLoading by remember { mutableStateOf(false) }
    // A playlist's cover can only be changed by a provider that keeps one of its own.
    val canEditPlaylistCover = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.PLAYLIST_COVERS)
    // The folders a listener files playlists into are only there when the provider keeps any.
    val canFilePlaylists = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.PLAYLIST_FOLDERS)
    // The folders can only be made and changed by a provider that lets the listener file them.
    val canEditFolders = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.FOLDER_EDITS)
    // The rules of a smart playlist are only there when the provider keeps smart playlists.
    val canEditSmartPlaylists = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.SMART_PLAYLISTS)
    // A provider that keeps biographies can say what an artist is about.
    val hasArtistBios = activeSession?.providerCapabilities
        ?.any { it.key == "artist_bios" } == true
    // A provider that counts likes on comments lets the listener take one back, and one that
    // takes comments lets the listener write one, answer one and delete one's own.
    val canLikeComments = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.COMMENT_LIKES)
    val canWriteComments = activeSession != null &&
        AndroidOperations.supports(activeSession, AndroidOperation.COMMENT_WRITING)
    // The listener's own id, so the comments they wrote are the ones they may delete.
    val listenerId = activeSession?.profile?.id?.takeIf { it.isNotBlank() }
    var createPlaylistOpen by rememberSaveable { mutableStateOf(false) }
    var renamePlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var renamePlaylistName by rememberSaveable { mutableStateOf("") }
    // The listener names a folder, so the folder waits until the name is given.
    var createFolderParent by rememberSaveable { mutableStateOf<String?>(null) }
    var createFolderOpen by rememberSaveable { mutableStateOf(false) }
    var renameFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameFolderName by rememberSaveable { mutableStateOf("") }
    var deleteFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteFolderName by rememberSaveable { mutableStateOf("") }
    // The listener puts a playlist or a folder into a folder, so the move waits until the
    // folder is chosen and the move cannot land on the wrong one.
    var moveKind by rememberSaveable { mutableStateOf<String?>(null) }
    var moveEntry by rememberSaveable { mutableStateOf<String?>(null) }
    var moveFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val folderPaths = remember(libraryState.outline) { folderPaths(libraryState.outline) }
    // A folder cannot sit inside itself or inside one of the folders inside it, so those
    // are not offered as choices.
    val moveTargets = remember(folderPaths, moveKind, moveEntry, moveFrom) {
        moveTargets(folderPaths, moveKind.orEmpty(), moveEntry.orEmpty(), moveFrom)
    }
    // The listener picks a picture for a playlist's cover, so the playlist waits until the
    // picture is chosen and the pick cannot land on the wrong one.
    var coverPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var coverPlaylistName by rememberSaveable { mutableStateOf("") }
    val coverLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val id = coverPlaylistId
        val name = coverPlaylistName
        coverPlaylistId = null
        coverPlaylistName = ""
        if (uri != null && id != null) {
            libraryActionsViewModel.setPlaylistCover(id, name, uri)
        }
    }
    val requestPlaylistCover: (Playlist) -> Unit = { playlist ->
        val id = playlist.id
        if (id != null) {
            coverPlaylistId = id
            coverPlaylistName = playlist.name
            coverLauncher.launch("image/*")
        }
    }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var saveQueueDialogOpen by rememberSaveable { mutableStateOf(false) }
    // The listener adds or changes a station, so the editor waits until the station is named.
    var stationEditor by remember { mutableStateOf<StationEditor?>(null) }
    val stationImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            val text = readStationList(context, uri)
            if (text == null) {
                stationsViewModel.reportUnreadableList()
            } else {
                stationsViewModel.import(text)
            }
        }
    }
    val route = backStackEntry?.destination?.route
    val showBottomBar = route != SonoraRoutes.NOW_PLAYING && route != SonoraRoutes.LYRICS
    var immersivePlayer by rememberSaveable { mutableStateOf(false) }

    val notificationPermission = rememberNotificationPermission()
    val updater = application.updater
    val appUpdateState by updater.state.collectAsStateWithLifecycle()
    val updatePromptVisible by updater.promptVisible.collectAsStateWithLifecycle()

    LaunchedEffect(updater) {
        kotlinx.coroutines.delay(2_500L)
        updater.checkForUpdates(automatic = true)
    }

    if (updatePromptVisible) {
        UpdateAvailableDialog(
            state = appUpdateState,
            onDownload = updater::downloadUpdate,
            onDismiss = updater::dismissPrompt,
            onInstallPermissionNeeded = updater::setInstallPermissionNeeded,
            onOpenRelease = { url -> org.sonora.app.ui.settings.openLink(context, url) },
        )
    }

    LaunchedEffect(playbackViewModel) {
        playbackViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(libraryActionsViewModel) {
        libraryActionsViewModel.messages.collect { message ->
            val resource = libraryMessageResource(message)
            snackbarHostState.showSnackbar(
                when (message) {
                    is LibraryMessage.AddedToPlaylist ->
                        context.getString(resource, message.track, message.playlist)
                    is LibraryMessage.CreatedPlaylist ->
                        context.getString(resource, message.name)
                    is LibraryMessage.RenamedPlaylist ->
                        context.getString(resource, message.name)
                    is LibraryMessage.PlaylistUnsaved ->
                        context.getString(resource, message.name)
                    is LibraryMessage.Saved ->
                        context.getString(resource, message.name)
                    is LibraryMessage.Unsaved ->
                        context.getString(resource, message.name)
                    is LibraryMessage.RemovedFromPlaylist ->
                        context.getString(resource, message.name)
                    is LibraryMessage.PlaylistVisibilityChanged ->
                        context.getString(
                            resource,
                            message.name,
                            context.getString(
                                if (message.isPublic) {
                                    R.string.playlist_visibility_public
                                } else {
                                    R.string.playlist_visibility_private
                                },
                            ),
                        )
                    is LibraryMessage.PlaylistCoverChanged ->
                        context.getString(resource, message.name)
                    is LibraryMessage.PlaylistCoverRemoved ->
                        context.getString(resource, message.name)
                    is LibraryMessage.FolderCreated ->
                        context.getString(resource, message.name)
                    is LibraryMessage.FolderRenamed ->
                        context.getString(resource, message.name)
                    is LibraryMessage.MovedToFolder ->
                        context.getString(resource, message.folder)
                    is LibraryMessage.Invalid ->
                        context.getString(resource)
                    is LibraryMessage.Failed ->
                        context.getString(resource, message.detail)
                    LibraryMessage.DeletedPlaylist -> context.getString(resource)
                    LibraryMessage.FolderDeleted -> context.getString(resource)
                    LibraryMessage.FolderLeft -> context.getString(resource)
                },
            )
        }
    }

    LaunchedEffect(navigationRequest) {
        if (navigationRequest?.openNowPlaying == true) {
            navController.navigate(SonoraRoutes.NOW_PLAYING) {
                launchSingleTop = true
            }
        }
        if (navigationRequest?.openQueue == true) queueOpen = true
        val sharedLink = navigationRequest?.sharedLink
        if (!sharedLink.isNullOrBlank()) {
            val resolved = runCatching { coreClient.resolveLink(sharedLink) }.getOrNull()
            val targetRoute = when (resolved?.kind) {
                "track" -> resolved.id?.let { SonoraRoutes.detail(DetailKind.Song, it) }
                "album" -> resolved.id?.let { SonoraRoutes.detail(DetailKind.Album, it) }
                "artist" -> resolved.id?.let { SonoraRoutes.detail(DetailKind.Artist, it) }
                "playlist" -> resolved.id?.let { SonoraRoutes.detail(DetailKind.Playlist, it) }
                "user" -> resolved.id?.let { SonoraRoutes.user(it) }
                else -> null
            }
            if (targetRoute != null) {
                navController.navigate(targetRoute) {
                    launchSingleTop = true
                }
            } else {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.link_unresolved),
                )
            }
        }
    }

    LaunchedEffect(repostsViewModel) {
        repostsViewModel.messages.collect { message ->
            val res = when (message) {
                RepostMessage.Reposted -> R.string.repost_added
                RepostMessage.Removed -> R.string.repost_removed
                RepostMessage.Failed -> R.string.repost_failed
            }
            snackbarHostState.showSnackbar(context.getString(res))
        }
    }

    LaunchedEffect(smartPlaylistViewModel) {
        smartPlaylistViewModel.messages.collect { message ->
            val resource = smartPlaylistMessageResource(message)
            snackbarHostState.showSnackbar(
                when (message) {
                    is SmartPlaylistMessage.Failed -> context.getString(resource, message.detail)
                    is SmartPlaylistMessage.Invalid -> context.getString(message.resource)
                    SmartPlaylistMessage.Created,
                    SmartPlaylistMessage.Saved -> {
                        // The library holds the playlists the provider knows, so a new one or
                        // a changed one is read again before the listener sees it.
                        libraryActionsViewModel.refresh()
                        context.getString(resource)
                    }
                },
            )
        }
    }

    LaunchedEffect(pinActionsViewModel) {
        pinActionsViewModel.messages.collect { message ->
            when (message) {
                is PinMessage.Unpinned -> snackbarHostState.showSnackbar(
                    message = context.getString(R.string.library_unpinned_item, message.name),
                )
                PinMessage.Failed -> snackbarHostState.showSnackbar(
                    message = context.getString(R.string.library_pin_failed),
                )
            }
        }
    }

    LaunchedEffect(historyViewModel) {
        historyViewModel.messages.collect { message ->
            when (message) {
                is HistoryMessage.Removed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(
                            historyMessageResource(message),
                            message.track,
                        ),
                        actionLabel = context.getString(R.string.common_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        historyViewModel.restore(message.token)
                    }
                }
                HistoryMessage.Cleared -> snackbarHostState.showSnackbar(
                    context.getString(historyMessageResource(message)),
                )
                is HistoryMessage.Failed -> snackbarHostState.showSnackbar(
                    context.getString(historyMessageResource(message), message.detail),
                )
            }
        }
    }

    LaunchedEffect(downloadsViewModel) {
        downloadsViewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(stationsViewModel) {
        stationsViewModel.messages.collect { message ->
            when (message) {
                is StationMessage.Imported -> snackbarHostState.showSnackbar(
                    context.resources.getQuantityString(
                        R.plurals.stations_imported,
                        message.count,
                        message.count,
                    ),
                )
                StationMessage.NoneFound -> snackbarHostState.showSnackbar(
                    context.getString(R.string.stations_none_found),
                )
                StationMessage.NotImported -> snackbarHostState.showSnackbar(
                    context.getString(R.string.stations_not_imported),
                )
                StationMessage.NotSaved -> snackbarHostState.showSnackbar(
                    context.getString(R.string.station_not_saved),
                )
                StationMessage.NotRemoved -> snackbarHostState.showSnackbar(
                    context.getString(R.string.station_not_removed),
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                val colors = Resonance.colors
                val bottomBarGradient = remember(colors.canvas) {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.32f to colors.canvas.copy(alpha = 0.88f),
                            0.65f to colors.canvas.copy(alpha = 0.97f),
                            1f to colors.canvas,
                        ),
                    )
                }
                val livePosition by playbackViewModel.positionMillis.collectAsStateWithLifecycle()
                val progress = if (playbackState.durationMillis > 0L) {
                    (livePosition.toFloat() / playbackState.durationMillis.toFloat())
                        .coerceIn(0f, 1f)
                } else {
                    0f
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bottomBarGradient)
                        .navigationBarsPadding(),
                ) {
                    NowPlayingBar(
                        track = playbackState.currentTrack,
                        playing = playbackState.playing,
                        progress = progress,
                        onPlayPause = playbackViewModel::togglePlayPause,
                        onOpenQueue = { queueOpen = true },
                        onSkipNext = if (playbackState.hasNext) playbackViewModel::next else null,
                        onSkipPrevious = if (playbackState.hasPrevious) {
                            playbackViewModel::previous
                        } else {
                            null
                        },
                        onOpenNowPlaying = {
                            navController.navigate(SonoraRoutes.NOW_PLAYING) {
                                launchSingleTop = true
                            }
                        },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppDestination.entries.forEach { destination ->
                            val selected = backStackEntry?.destination?.route == destination.route
                            val interaction = remember { MutableInteractionSource() }
                            val iconPainter = when (destination) {
                                AppDestination.Home -> ResonanceIcons.home
                                AppDestination.Search -> ResonanceIcons.search
                                AppDestination.Library -> ResonanceIcons.library
                                AppDestination.Settings -> ResonanceIcons.settings
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        role = Role.Tab,
                                        onClick = {
                                            focusManager.clearFocus(force = true)
                                            keyboardController?.hide()
                                            navController.navigate(destination.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                    )
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    painter = iconPainter,
                                    contentDescription = null,
                                    tint = if (selected) colors.accent else colors.inkMuted.copy(alpha = 0.72f),
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = stringResource(destination.label),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = androidx.compose.ui.unit.TextUnit(
                                            0.15f,
                                            androidx.compose.ui.unit.TextUnitType.Sp,
                                        ),
                                    ),
                                    color = if (selected) colors.ink else colors.inkMuted.copy(alpha = 0.72f),
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) colors.accent else Color.Transparent),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { contentPadding ->
        val tabRoutes = remember {
            setOf(
                SonoraRoutes.HOME,
                SonoraRoutes.SEARCH,
                SonoraRoutes.LIBRARY,
                SonoraRoutes.SETTINGS,
            )
        }
        val sheetRoutes = remember {
            setOf(SonoraRoutes.NOW_PLAYING, SonoraRoutes.LYRICS)
        }
        NavHost(
            navController = navController,
            startDestination = SonoraRoutes.HOME,
            enterTransition = {
                val target = targetState.destination.route
                val initial = initialState.destination.route
                when {
                    target in sheetRoutes -> ResonanceTransitions.sheetEnter
                    target in tabRoutes && initial in tabRoutes -> ResonanceTransitions.tabEnter
                    else -> ResonanceTransitions.pushEnter
                }
            },
            exitTransition = {
                val target = targetState.destination.route
                val initial = initialState.destination.route
                when {
                    target in sheetRoutes -> ResonanceTransitions.tabExit
                    target in tabRoutes && initial in tabRoutes -> ResonanceTransitions.tabExit
                    else -> ResonanceTransitions.pushExit
                }
            },
            popEnterTransition = {
                val target = targetState.destination.route
                val initial = initialState.destination.route
                when {
                    initial in sheetRoutes -> ResonanceTransitions.tabEnter
                    target in tabRoutes && initial in tabRoutes -> ResonanceTransitions.tabEnter
                    else -> ResonanceTransitions.popEnter
                }
            },
            popExitTransition = {
                val target = targetState.destination.route
                val initial = initialState.destination.route
                when {
                    initial in sheetRoutes -> ResonanceTransitions.sheetExit
                    target in tabRoutes && initial in tabRoutes -> ResonanceTransitions.tabExit
                    else -> ResonanceTransitions.popExit
                }
            },
            modifier = if (showBottomBar) Modifier.padding(contentPadding) else Modifier,
        ) {
            composable(SonoraRoutes.HOME) {
                val homeViewModel: HomeViewModel = viewModel()
                val state by homeViewModel.state.collectAsStateWithLifecycle()
                HomeScreen(
                    state = state,
                    onRetry = homeViewModel::refresh,
                    onPlayTrack = playbackViewModel::play,
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onOpenAlbum = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, id))
                    },
                    onOpenArtist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Artist, id))
                    },
                    onOpenPlaylist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, id))
                    },
                    savedTrackIds = effectiveSavedTrackIds,
                    pinnedTrackIds = pinnedSongIds,
                    onToggleTrackPin = { track ->
                        val id = track.id ?: return@HomeScreen
                        pinActionsViewModel.setPinned(
                            Pin(
                                kind = Pin.KIND_SONG,
                                id = id,
                                name = track.name,
                                subtitle = track.artistNames,
                                cover = track.cover,
                            ),
                            id !in pinnedSongIds,
                        )
                    },
                    onToggleTrackSaved = toggleTrackFavorite,
                    onAddTrackToPlaylist = libraryActionsViewModel::requestAddToPlaylist,
                    onShowSongDetails = { track ->
                        val id = track.id
                        if (id != null) {
                            navController.navigate(SonoraRoutes.detail(DetailKind.Song, id))
                        }
                    },
                    onStartRadio = if (canStartRadio) {
                        { track -> playbackViewModel.startRadio(track) }
                    } else {
                        null
                    },
                    downloads = downloadActions,
                    onOpenGenre = { id ->
                        navController.navigate(SonoraRoutes.category(id))
                    },
                    onOpenShelf = { id ->
                        navController.navigate(SonoraRoutes.shelf(id))
                    },
                    currentTrackId = playbackState.currentTrack?.id,
                    playing = playbackState.playing,
                    ambientCoverUrl = playbackState.currentTrack?.cover,
                    onOpenAccount = {
                        navController.navigate(SonoraRoutes.SETTINGS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(SonoraRoutes.SEARCH) {
                val searchViewModel: SearchViewModel = viewModel()
                val state by searchViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(session?.sessionEpoch) {
                    if (session != null) {
                        browseViewModel.refresh()
                    }
                }
                SearchScreen(
                    state = state,
                    onQueryChange = searchViewModel::onQueryChange,
                    onClear = searchViewModel::clear,
                    onSubmit = searchViewModel::submit,
                    onOpenHit = { hit ->
                        searchViewModel.remember(hit)
                        val song = hit.track
                        val id = hit.id
                        when {
                            song != null && hit.kind == "song" -> playbackViewModel.play(song)
                            id != null && hit.kind == "artist" -> navController.navigate(
                                SonoraRoutes.detail(DetailKind.Artist, id),
                            )
                            id != null && hit.kind == "album" -> navController.navigate(
                                SonoraRoutes.detail(DetailKind.Album, id),
                            )
                            id != null && hit.kind == "playlist" -> navController.navigate(
                                SonoraRoutes.detail(DetailKind.Playlist, id),
                            )
                        }
                    },
                    onForgetHit = searchViewModel::forget,
                    onRememberHit = searchViewModel::remember,
                    onPlayTrack = playbackViewModel::play,
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onOpenAlbum = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, id))
                    },
                    onOpenArtist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Artist, id))
                    },
                    onOpenPlaylist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, id))
                    },
                    savedTrackIds = effectiveSavedTrackIds,
                    pinnedTrackIds = pinnedSongIds,
                    onToggleTrackPin = { track ->
                        val id = track.id ?: return@SearchScreen
                        pinActionsViewModel.setPinned(
                            Pin(
                                kind = Pin.KIND_SONG,
                                id = id,
                                name = track.name,
                                subtitle = track.artistNames,
                                cover = track.cover,
                            ),
                            id !in pinnedSongIds,
                        )
                    },
                    onToggleTrackSaved = toggleTrackFavorite,
                    onAddTrackToPlaylist = libraryActionsViewModel::requestAddToPlaylist,
                    onShowSongDetails = { track ->
                        val id = track.id
                        if (id != null) {
                            navController.navigate(SonoraRoutes.detail(DetailKind.Song, id))
                        }
                    },
                    onStartRadio = if (canStartRadio) {
                        { track -> playbackViewModel.startRadio(track) }
                    } else {
                        null
                    },
                    downloads = downloadActions,
                    onOpenBrowse = {
                        navController.navigate(SonoraRoutes.BROWSE)
                    },
                    browseCategories = browseState.categories,
                    browseLoading = browseState.loading,
                    onOpenCategory = { id ->
                        navController.navigate(SonoraRoutes.category(id))
                    },
                    currentTrackId = playbackState.currentTrack?.id,
                    playing = playbackState.playing,
                )
            }
            composable(SonoraRoutes.LIBRARY) {
                LibraryScreen(
                    session = session,
                    state = libraryState,
                    onRetry = libraryActionsViewModel::refresh,
                    onPlayTrack = playbackViewModel::play,
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onOpenAlbum = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, id))
                    },
                    onOpenArtist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Artist, id))
                    },
                    onOpenPlaylist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, id))
                    },
                    onBrowseHome = {
                        navController.navigate(SonoraRoutes.HOME) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                        }
                    },
                    onBrowseSearch = {
                        navController.navigate(SonoraRoutes.SEARCH) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                        }
                    },
                    onCreatePlaylist = { createPlaylistOpen = true },
                    onImportPlaylist = {
                        playlistImportViewModel.reset()
                        navController.navigate(SonoraRoutes.PLAYLIST_IMPORT) {
                            launchSingleTop = true
                        }
                    },
                    localPlaylists = localPlaylists,
                    onOpenLocalPlaylist = { id ->
                        navController.navigate(SonoraRoutes.localPlaylist(id)) {
                            launchSingleTop = true
                        }
                    },
                    onDeleteLocalPlaylist = { id ->
                        application.localPlaylistStore.delete(id)
                    },
                    onOpenLikedSongs = if (isSignedIn) {
                        {
                            navController.navigate(SonoraRoutes.LIKED_SONGS) {
                                launchSingleTop = true
                            }
                        }
                    } else {
                        null
                    },
                    onCreateSmartPlaylist = if (canEditSmartPlaylists) {
                        {
                            navController.navigate(SonoraRoutes.SMART_PLAYLIST_NEW) {
                                launchSingleTop = true
                            }
                        }
                    } else {
                        null
                    },
                    onEditSmartRules = if (canEditSmartPlaylists) {
                        { playlist ->
                            val id = playlist.id
                            if (id != null) {
                                navController.navigate(SonoraRoutes.smartPlaylist(id)) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    } else {
                        null
                    },
                    onOpenHistory = {
                        navController.navigate(SonoraRoutes.HISTORY) {
                            launchSingleTop = true
                        }
                    },
                    onOpenPins = {
                        navController.navigate(SonoraRoutes.PINS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenStations = {
                        navController.navigate(SonoraRoutes.STATIONS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDownloads = {
                        navController.navigate(SonoraRoutes.DOWNLOADS) {
                            launchSingleTop = true
                        }
                    },
                    downloads = downloadActions,
                    pinnedAlbumIds = pinnedAlbumIds,
                    pinnedArtistIds = pinnedArtistIds,
                    pinnedPlaylistIds = pinnedPlaylistIds,
                    pinnedSongIds = pinnedSongIds,
                    onTogglePin = pinActionsViewModel::setPinned,
                    onUnsavedTrack = { track ->
                        val id = track.id
                        if (id != null) {
                            libraryActionsViewModel.setTrackSaved(id, false, track.name)
                        }
                    },
                    onUnsavedAlbum = { album ->
                        val id = album.id
                        if (id != null) {
                            libraryActionsViewModel.setAlbumSaved(id, false, album.name)
                        }
                    },
                    onUnsavedArtist = { artist ->
                        val id = artist.id
                        if (id != null) {
                            libraryActionsViewModel.setArtistSaved(id, false, artist.name)
                        }
                    },
                    onRenamePlaylist = { playlist ->
                        renamePlaylistId = playlist.id
                        renamePlaylistName = playlist.name
                    },
                    onDeletePlaylist = { playlist ->
                        val id = playlist.id
                        if (id != null) {
                            libraryActionsViewModel.deletePlaylist(id)
                        }
                    },
                    onChangePlaylistCover = if (canEditPlaylistCover) {
                        requestPlaylistCover
                    } else {
                        null
                    },
                    onResetPlaylistCover = if (canEditPlaylistCover) {
                        { playlist ->
                            val id = playlist.id
                            if (id != null) {
                                libraryActionsViewModel.resetPlaylistCover(id, playlist.name)
                            }
                        }
                    } else {
                        null
                    },
                    onUnsavedPlaylist = { playlist ->
                        val id = playlist.id
                        if (id != null) {
                            libraryActionsViewModel.setPlaylistSaved(id, false, playlist.name)
                        }
                    },
                    onShowSongDetails = { track ->
                        val id = track.id
                        if (id != null) {
                            navController.navigate(SonoraRoutes.detail(DetailKind.Song, id))
                        }
                    },
                    onStartRadio = if (canStartRadio) {
                        { track -> playbackViewModel.startRadio(track) }
                    } else {
                        null
                    },
                    onOpenFolder = if (canFilePlaylists) {
                        { id ->
                            navController.navigate(SonoraRoutes.folder(id))
                        }
                    } else {
                        {}
                    },
                    onMoveToFolder = if (canEditFolders) {
                        { kind, id ->
                            moveKind = kind
                            moveEntry = id
                            moveFrom = null
                        }
                    } else {
                        null
                    },
                    onCreateFolder = if (canEditFolders) {
                        {
                            createFolderParent = null
                            createFolderOpen = true
                        }
                    } else {
                        null
                    },
                )
            }
            composable(SonoraRoutes.SETTINGS) {
                val coreStatus by coreClient.status.collectAsStateWithLifecycle()
                val session by coreClient.session.collectAsStateWithLifecycle()
                val settingsViewModel: SettingsViewModel = viewModel()
                val accountState by settingsViewModel.state.collectAsStateWithLifecycle()
                val pendingCookie by settingsViewModel.pendingCookie.collectAsStateWithLifecycle()
                val localState by settingsViewModel.localState.collectAsStateWithLifecycle()
                val scrobbleState by settingsViewModel.scrobbleState.collectAsStateWithLifecycle()
                val updateState by settingsViewModel.updateState.collectAsStateWithLifecycle()
                val localPermission = rememberLocalAudioPermission()
                LaunchedEffect(Unit) {
                    settingsViewModel.loadProviders()
                    settingsViewModel.loadScrobbleServices()
                }
                // The listener leaves the app to approve a scrobbling link in a browser, so the
                // link is asked for again when the app comes back.
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    settingsViewModel.resumeScrobbleLink()
                }
                var openManualImportRequest by remember { mutableIntStateOf(0) }
                val signInLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult(),
                ) { result ->
                    if (result.resultCode == YouTubeSignInActivity.RESULT_PASTE_COOKIE) {
                        openManualImportRequest += 1
                    }
                }
                SettingsScreen(
                    nativeStatus = coreStatus,
                    session = session,
                    accountState = accountState,
                    pendingCookie = pendingCookie,
                    notificationsRequired = notificationPermission.required,
                    notificationsAllowed = notificationPermission.allowed,
                    settings = settings,
                    openManualImportRequest = openManualImportRequest,
                    onRequestNotifications = { notificationPermission.request() },
                    onSignInWithBrowser = {
                        signInLauncher.launch(Intent(context, YouTubeSignInActivity::class.java))
                    },
                    onPendingCookieChange = settingsViewModel::updatePendingCookie,
                    onFindProfiles = settingsViewModel::findProfiles,
                    onSelectProfile = settingsViewModel::selectProfile,
                    onDismissProfiles = settingsViewModel::dismissProfiles,
                    onLoadStoredAccounts = settingsViewModel::loadStoredAccounts,
                    onSignOut = settingsViewModel::signOut,
                    onSignInPasswordAccount = settingsViewModel::signInPasswordAccount,
                    onSignInCookieAccount = settingsViewModel::signInCookieAccount,
                    onSignOutAccount = settingsViewModel::signOutAccount,
                    onUseStoredAccount = settingsViewModel::useStoredAccount,
                    localState = localState,
                    localPermissionRequired = localPermission.required,
                    localPermissionAllowed = localPermission.allowed,
                    onScanLocalLibrary = settingsViewModel::scanLocalLibrary,
                    onRequestLocalPermission = { localPermission.request() },
                    onStreamQualityChange = settingsViewModel::setStreamQuality,
                    onSponsorBlockChange = settingsViewModel::setSponsorBlock,
                    onSkipAiMusicChange = settingsViewModel::setSkipAiMusic,
                    onAutoplayChange = settingsViewModel::setAutoplay,
                    onStayAwakeChange = settingsViewModel::setStayAwake,
                    onNormaliseChange = settingsViewModel::setNormalise,
                    onKeepTracksChange = settingsViewModel::setKeepTracks,
                    onCacheSizeChange = settingsViewModel::setCacheSizeGb,
                    downloadsUsedBytes = downloadsState.usedBytes,
                    onOpenDownloads = {
                        navController.navigate(SonoraRoutes.DOWNLOADS) {
                            launchSingleTop = true
                        }
                    },
                    onRemoveDownloads = { downloadsViewModel.removeAll() },
                    onOpenSessions = {
                        navController.navigate(SonoraRoutes.SESSIONS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenRemoteDevices = {
                        navController.navigate(SonoraRoutes.REMOTE_DEVICES) {
                            launchSingleTop = true
                        }
                    },
                    onLyricsChange = settingsViewModel::setLyrics,
                    updateState = updateState,
                    onCheckForUpdates = settingsViewModel::checkForUpdates,
                    onDownloadUpdate = settingsViewModel::downloadUpdate,
                    onInstallPermissionNeeded = settingsViewModel::setInstallPermissionNeeded,
                    scrobbleState = scrobbleState,
                    onScrobbleConnect = settingsViewModel::connectScrobble,
                    onScrobbleDisconnect = settingsViewModel::disconnectScrobble,
                    onScrobbleCancel = settingsViewModel::cancelScrobbleLink,
                    onScrobbleEnabledChange = settingsViewModel::setScrobbleEnabled,
                    onScrobblePercentChange = settingsViewModel::setScrobblePercent,
                    onScrobbleFullPlayChange = settingsViewModel::setScrobbleFullPlay,
                    onScrobbleProviderChange = settingsViewModel::setScrobbleProvider,
                    onThemeChange = settingsViewModel::setTheme,
                    onDynamicColorChange = settingsViewModel::setDynamicColor,
                    onLanguageChange = { language ->
                        settingsViewModel.setLanguage(language)
                        // The app draws itself in the language of its context, so the window
                        // is opened again to pick the new one up.
                        context.findActivity()?.recreate()
                    },
                )
            }
            composable(SonoraRoutes.NOW_PLAYING) {
                KeepScreenAwake(settings.stayAwake)
                ImmersiveSystemBars(immersivePlayer)
                NowPlayingScreen(
                    state = playbackState,
                    lyricsEnabled = settings.lyrics.enabled,
                    onBack = {
                        immersivePlayer = false
                        navController.navigateUp()
                    },
                    onPlayPause = playbackViewModel::togglePlayPause,
                    onPrevious = playbackViewModel::previous,
                    onNext = playbackViewModel::next,
                    onSeek = playbackViewModel::seekTo,
                    onShuffleChange = playbackViewModel::setShuffleEnabled,
                    onCycleRepeat = playbackViewModel::cycleRepeatMode,
                    onOpenQueue = { queueOpen = true },
                    onOpenLyrics = {
                        navController.navigate(SonoraRoutes.LYRICS) {
                            launchSingleTop = true
                        }
                    },
                    onSetSleepTimer = playbackViewModel::setSleepTimer,
                    positionMillis = playbackViewModel.positionMillis.collectAsStateWithLifecycle().value,
                    immersive = immersivePlayer,
                    onToggleImmersive = { immersivePlayer = !immersivePlayer },
                    saved = playbackState.currentTrack?.id in effectiveSavedTrackIds,
                    onToggleSaved = toggleTrackFavorite,
                    onAddToPlaylist = if (session?.authenticated == true) {
                        libraryActionsViewModel::requestAddToPlaylist
                    } else {
                        null
                    },
                    onStartRadio = if (canStartRadio) {
                        { track -> playbackViewModel.startRadio(track) }
                    } else {
                        null
                    },
                    onShowSongDetails = { track ->
                        val id = track.id
                        if (id != null) {
                            immersivePlayer = false
                            navController.navigate(SonoraRoutes.detail(DetailKind.Song, id))
                        }
                    },
                    onOpenAlbum = { albumId ->
                        immersivePlayer = false
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, albumId))
                    },
                    onOpenArtist = { artistId ->
                        immersivePlayer = false
                        navController.navigate(SonoraRoutes.detail(DetailKind.Artist, artistId))
                    },
                    downloads = downloadActions,
                )
            }
            composable(SonoraRoutes.LYRICS) {
                ImmersiveSystemBars(immersivePlayer)
                val lyricsViewModel: LyricsViewModel = viewModel()
                val lyricsState by lyricsViewModel.state.collectAsStateWithLifecycle()
                val playingTrackId = playbackState.currentTrack?.id
                val lyricsRequest = settings.lyrics.request
                LaunchedEffect(playingTrackId, lyricsRequest) {
                    playingTrackId?.let { lyricsViewModel.load(it) }
                }
                val lyricsPosition by playbackViewModel.positionMillis.collectAsStateWithLifecycle()
                LyricsScreen(
                    state = lyricsState,
                    positionMillis = lyricsPosition,
                    playing = playbackState.playing,
                    onSeek = playbackViewModel::seekTo,
                    trackTitle = playbackState.currentTrack?.name,
                    trackArtist = playbackState.currentTrack?.artistNames,
                    trackCover = playbackState.currentTrack?.cover,
                    onBack = {
                        immersivePlayer = false
                        navController.navigateUp()
                    },
                    onSelectSource = lyricsViewModel::select,
                    onRetry = {
                        playingTrackId?.let { lyricsViewModel.load(it, force = true) }
                    },
                    immersive = immersivePlayer,
                    onToggleImmersive = { immersivePlayer = !immersivePlayer },
                )
            }
            composable(SonoraRoutes.HISTORY) {
                val historyState by historyViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    historyViewModel.refresh()
                }
                val historyTitle = stringResource(R.string.history_title)
                HistoryScreen(
                    state = historyState,
                    onRetry = historyViewModel::refresh,
                    onBack = navController::navigateUp,
                    onPlayTrack = { track ->
                        val tracks = historyState.plays.map { it.track }
                        val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                        if (tracks.size > 1) {
                            playbackViewModel.playFromList(tracks, idx, historyTitle)
                        } else {
                            playbackViewModel.play(track)
                        }
                    },
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onRemove = historyViewModel::remove,
                    onClear = historyViewModel::clear,
                    downloads = downloadActions,
                )
            }
            composable(SonoraRoutes.PINS) {
                PinsScreen(
                    pins = pins,
                    onBack = navController::navigateUp,
                    onOpenPin = { pin ->
                        when {
                            pin.isPlaylist -> navController.navigate(
                                SonoraRoutes.detail(DetailKind.Playlist, pin.id),
                            )
                            pin.isAlbum -> navController.navigate(
                                SonoraRoutes.detail(DetailKind.Album, pin.id),
                            )
                            pin.isArtist -> navController.navigate(
                                SonoraRoutes.detail(DetailKind.Artist, pin.id),
                            )
                            pin.isSong -> navController.navigate(
                                SonoraRoutes.detail(DetailKind.Song, pin.id),
                            )
                        }
                    },
                    onUnpin = { pin -> pinActionsViewModel.setPinned(pin, false) },
                )
            }
            composable(SonoraRoutes.STATIONS) {
                val stationsState by stationsViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    stationsViewModel.refresh()
                }
                StationsScreen(
                    state = stationsState,
                    onRetry = stationsViewModel::refresh,
                    onBack = navController::navigateUp,
                    onPlay = { station -> playbackViewModel.play(station.track()) },
                    onEdit = { station ->
                        stationEditor = StationEditor(station, station.draft())
                    },
                    onRemove = { station -> stationsViewModel.remove(station) },
                    onAdd = { stationEditor = StationEditor(null, StationDraft()) },
                    onImport = { stationImportLauncher.launch("*/*") },
                )
            }
            composable(SonoraRoutes.DOWNLOADS) {
                val downloadsTitle = stringResource(R.string.downloads_title)
                DownloadsScreen(
                    state = downloadsState,
                    onBack = navController::navigateUp,
                    onPlay = { entry ->
                        val downloaded = downloadsState.downloaded
                        val tracks = downloaded.map { it.track() }
                        val idx = downloaded.indexOfFirst {
                            it.trackId == entry.trackId && it.scope == entry.scope
                        }.coerceAtLeast(0)
                        playbackViewModel.playFromList(tracks, idx, downloadsTitle)
                    },
                    onRemove = { entry -> downloadsViewModel.remove(entry) },
                    onCancel = { running -> downloadsViewModel.cancel(running) },
                    onCancelAll = { downloadsViewModel.cancelAll() },
                    onRemoveAll = { downloadsViewModel.removeAll() },
                )
            }
            composable(SonoraRoutes.PLAYLIST_IMPORT) {
                val importState by playlistImportViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(importState.result) {
                    val outcome = importState.result ?: return@LaunchedEffect
                    playlistImportViewModel.consumeResult()
                    when (outcome) {
                        is ImportResult.Local -> {
                            navController.navigate(SonoraRoutes.localPlaylist(outcome.playlistId)) {
                                popUpTo(SonoraRoutes.PLAYLIST_IMPORT) { inclusive = true }
                            }
                        }
                        is ImportResult.Remote -> {
                            libraryActionsViewModel.refresh()
                            navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, outcome.playlistId)) {
                                popUpTo(SonoraRoutes.PLAYLIST_IMPORT) { inclusive = true }
                            }
                        }
                    }
                }
                PlaylistImportScreen(
                    state = importState,
                    signedIn = session?.authenticated == true,
                    onBack = navController::navigateUp,
                    onSelectTab = playlistImportViewModel::selectTab,
                    onSpotifyUrlChange = playlistImportViewModel::updateSpotifyUrl,
                    onTextListChange = playlistImportViewModel::updateTextList,
                    onPlaylistNameChange = playlistImportViewModel::updatePlaylistName,
                    onSaveToAccountChange = playlistImportViewModel::setSaveToAccount,
                    onImportSpotify = playlistImportViewModel::importSpotifyLink,
                    onImportFile = playlistImportViewModel::importFile,
                    onImportText = playlistImportViewModel::importTextList,
                    onToggleRow = playlistImportViewModel::toggleRow,
                    onRetryUnmatched = playlistImportViewModel::retryUnmatched,
                    onPickMatch = playlistImportViewModel::pickMatch,
                    onSearchManual = playlistImportViewModel::searchManual,
                    onBackToChoose = playlistImportViewModel::backToChoose,
                    onSavePlaylist = playlistImportViewModel::savePlaylist,
                )
            }
            composable(SonoraRoutes.LOCAL_PLAYLIST) { entry ->
                val rawId = entry.arguments?.getString("id").orEmpty()
                val decodedId = remember(rawId) { android.net.Uri.decode(rawId) }
                val playlist = remember(localPlaylists, decodedId) {
                    localPlaylists.firstOrNull { it.id == decodedId }
                }
                var renameOpen by remember { mutableStateOf(false) }
                var copying by remember { mutableStateOf(false) }
                val copiedMessage = stringResource(R.string.local_playlist_copied)
                LocalPlaylistScreen(
                    playlist = playlist,
                    signedIn = session?.authenticated == true,
                    copyingToAccount = copying,
                    currentTrackId = playbackState.currentTrack?.id,
                    playing = playbackState.playing,
                    onBack = navController::navigateUp,
                    onPlayTrack = { track ->
                        val tracks = playlist?.tracks.orEmpty()
                        val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                        if (tracks.isNotEmpty()) {
                            playbackViewModel.playFromList(tracks, idx, playlist?.name)
                        } else {
                            playbackViewModel.play(track)
                        }
                    },
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onRemoveTrackAt = { index ->
                        application.localPlaylistStore.removeTrackAt(decodedId, index)
                    },
                    onResolveUnmatched = { index, track ->
                        application.localPlaylistStore.resolveUnmatched(decodedId, index, track)
                    },
                    onRemoveUnmatchedAt = { index ->
                        application.localPlaylistStore.removeUnmatchedAt(decodedId, index)
                    },
                    onSearchManual = playlistImportViewModel::searchManual,
                    onRename = { renameOpen = true },
                    onDelete = {
                        application.localPlaylistStore.delete(decodedId)
                        navController.navigateUp()
                    },
                    onCopyToAccount = {
                        val current = playlist ?: return@LocalPlaylistScreen
                        copying = true
                        appScope.launch {
                            try {
                                val remoteId = playlistImportViewModel.copyLocalToAccount(current)
                                if (remoteId != null) {
                                    libraryActionsViewModel.refresh()
                                    snackbarHostState.showSnackbar(copiedMessage)
                                    navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, remoteId)) {
                                        launchSingleTop = true
                                    }
                                }
                            } finally {
                                copying = false
                            }
                        }
                    },
                )
                if (renameOpen && playlist != null) {
                    NameDialog(
                        title = stringResource(R.string.playlist_rename),
                        label = stringResource(R.string.playlist_new_name),
                        confirmLabel = stringResource(R.string.playlist_rename),
                        initialValue = playlist.name,
                        onConfirm = { name ->
                            renameOpen = false
                            application.localPlaylistStore.rename(playlist.id, name)
                        },
                        onDismiss = { renameOpen = false },
                    )
                }
            }
            composable(SonoraRoutes.LIKED_SONGS) {
                val accountLikedTracks = remember(libraryState.library) {
                    libraryState.library?.tracks.orEmpty().filter { !it.local }
                }
                val likedTitle = stringResource(R.string.local_liked_songs_title)
                val likedPlaylist = remember(accountLikedTracks, likedTitle) {
                    org.sonora.app.core.model.LocalPlaylist(
                        id = "account_liked_songs",
                        name = likedTitle,
                        createdAt = 0L,
                        tracks = accountLikedTracks,
                    )
                }
                LocalPlaylistScreen(
                    playlist = likedPlaylist,
                    signedIn = isSignedIn,
                    metaLabel = stringResource(R.string.library_liked_playlist_meta, accountLikedTracks.size),
                    removeLabel = stringResource(R.string.now_playing_unsave),
                    showOverflowMenu = false,
                    currentTrackId = playbackState.currentTrack?.id,
                    playing = playbackState.playing,
                    onBack = navController::navigateUp,
                    onPlayTrack = { track ->
                        val idx = accountLikedTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                        if (accountLikedTracks.isNotEmpty()) {
                            playbackViewModel.playFromList(accountLikedTracks, idx, likedTitle)
                        } else {
                            playbackViewModel.play(track)
                        }
                    },
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onRemoveTrackAt = { index ->
                        val track = accountLikedTracks.getOrNull(index) ?: return@LocalPlaylistScreen
                        val id = track.id ?: return@LocalPlaylistScreen
                        libraryActionsViewModel.setTrackSaved(id, false, track.name)
                    },
                    onRename = {},
                    onDelete = {},
                    onCopyToAccount = {},
                )
            }
            composable(SonoraRoutes.BROWSE) {
                LaunchedEffect(session?.sessionEpoch) {
                    if (session != null) {
                        browseViewModel.refresh()
                    }
                }
                BrowseScreen(
                    state = browseState,
                    onRetry = { browseViewModel.refresh(force = true) },
                    onBack = navController::navigateUp,
                    onOpenCategory = { id ->
                        navController.navigate(SonoraRoutes.category(id))
                    },
                    onOpenEditorsPicks = {
                        navController.navigate(SonoraRoutes.BROWSE_PICKS)
                    },
                    hasEditorsPicks = hasEditorsPicks,
                    hasNewReleases = hasNewReleases,
                    onOpenNewReleases = {
                        navController.navigate(SonoraRoutes.NEW_RELEASES) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(SonoraRoutes.BROWSE_PICKS) {
                val genreViewModel: GenreViewModel = viewModel()
                val genreState by genreViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    genreViewModel.loadEditorsPicks()
                }
                GenreScreen(
                    state = genreState,
                    onRetry = genreViewModel::loadEditorsPicks,
                    onBack = navController::navigateUp,
                    title = stringResource(R.string.browse_editors_picks),
                    onPlayTrack = playbackViewModel::play,
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onOpenAlbum = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, id))
                    },
                    onOpenArtist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Artist, id))
                    },
                    onOpenPlaylist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, id))
                    },
                    onOpenGenre = { id ->
                        navController.navigate(SonoraRoutes.category(id))
                    },
                    onOpenShelf = { id ->
                        navController.navigate(SonoraRoutes.shelf(id))
                    },
                    pinnedTrackIds = pinnedSongIds,
                    onToggleTrackPin = { track ->
                        val id = track.id ?: return@GenreScreen
                        pinActionsViewModel.setPinned(
                            Pin(
                                kind = Pin.KIND_SONG,
                                id = id,
                                name = track.name,
                                subtitle = track.artistNames,
                                cover = track.cover,
                            ),
                            id !in pinnedSongIds,
                        )
                    },
                    downloads = downloadActions,
                )
            }
            composable(
                route = SonoraRoutes.BROWSE_PAGE,
                arguments = listOf(
                    navArgument("kind") { type = NavType.StringType },
                    navArgument("id") { type = NavType.StringType },
                ),
            ) {
                val genreViewModel: GenreViewModel = viewModel()
                val genreState by genreViewModel.state.collectAsStateWithLifecycle()
                val kind = it.arguments?.getString("kind")
                val id = it.arguments?.getString("id").orEmpty()
                LaunchedEffect(kind, id) {
                    when (kind) {
                        BrowseKind.Shelf.name.lowercase() -> genreViewModel.loadShelf(id)
                        else -> genreViewModel.loadCategory(id)
                    }
                }
                GenreScreen(
                    state = genreState,
                    onRetry = {
                        when (kind) {
                            BrowseKind.Shelf.name.lowercase() -> genreViewModel.loadShelf(id)
                            else -> genreViewModel.loadCategory(id)
                        }
                    },
                    onBack = navController::navigateUp,
                    onPlayTrack = playbackViewModel::play,
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onOpenAlbum = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, id))
                    },
                    onOpenArtist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Artist, id))
                    },
                    onOpenPlaylist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, id))
                    },
                    onOpenGenre = { id ->
                        navController.navigate(SonoraRoutes.category(id))
                    },
                    onOpenShelf = { id ->
                        navController.navigate(SonoraRoutes.shelf(id))
                    },
                    pinnedTrackIds = pinnedSongIds,
                    onToggleTrackPin = { track ->
                        val id = track.id ?: return@GenreScreen
                        pinActionsViewModel.setPinned(
                            Pin(
                                kind = Pin.KIND_SONG,
                                id = id,
                                name = track.name,
                                subtitle = track.artistNames,
                                cover = track.cover,
                            ),
                            id !in pinnedSongIds,
                        )
                    },
                    downloads = downloadActions,
                )
            }
            composable(
                route = SonoraRoutes.DETAIL,
                arguments = listOf(
                    navArgument("kind") { type = NavType.StringType },
                    navArgument("id") { type = NavType.StringType },
                ),
            ) {
                val detailViewModel: DetailViewModel = viewModel()
                val state by detailViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(detailViewModel) {
                    libraryActionsViewModel.changes.collect { detailViewModel.refresh() }
                }
                LaunchedEffect(detailViewModel) {
                    detailViewModel.messages.collect { message ->
                        when (message) {
                            CommentMessage.DeleteFailed -> snackbarHostState.showSnackbar(
                                context.getString(R.string.toast_comment_delete_failed),
                            )
                        }
                    }
                }
                val savedAlbum = state.album?.album?.id?.let { id ->
                    libraryState.library?.albums?.any { it.id == id } == true
                } == true
                val savedArtist = state.artist?.id?.let { id ->
                    libraryState.library?.artists?.any { it.id == id } == true
                } == true
                val savedPlaylist = state.playlist?.playlist?.id?.let { id ->
                    libraryState.library?.playlists?.any { it.id == id } == true
                } == true
                val activeSession = session
                val canReorderPlaylist = activeSession != null &&
                    AndroidOperations.supports(activeSession, AndroidOperation.PLAYLIST_ORDER) &&
                    state.playlist?.playlist?.owned == true
                // A comment left on the song that plays stays at the moment the song is at, and
                // one left on a song that does not play stays at its start.
                val isCurrentSongDetail = playbackState.currentTrack?.id != null &&
                    playbackState.currentTrack?.id == state.song?.track?.id
                val commentMoment = if (isCurrentSongDetail) {
                    val songPosition by playbackViewModel.positionMillis.collectAsStateWithLifecycle()
                    songPosition
                } else {
                    0L
                }
                DetailScreen(
                    state = state,
                    onBack = navController::navigateUp,
                    onRetry = detailViewModel::refresh,
                    onPlayTrack = { track ->
                        val list = state.tracks
                        val idx = list.indexOfFirst { it.id == track.id }
                        val label = state.album?.album?.name
                            ?: state.artist?.name
                            ?: state.playlist?.playlist?.name
                        if (list.size > 1 && idx >= 0) {
                            playbackViewModel.playFromList(list, idx, label)
                        } else {
                            playbackViewModel.play(track)
                        }
                    },
                    onQueueTrack = playbackViewModel::queue,
                    onPlayNextTrack = playbackViewModel::playNext,
                    onPlayLastTrack = playbackViewModel::playLast,
                    onOpenAlbum = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, id))
                    },
                    onOpenArtist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Artist, id))
                    },
                    savedAlbum = savedAlbum,
                    savedArtist = savedArtist,
                    savedPlaylist = savedPlaylist,
                    savedTrackIds = savedTrackIds,
                    savedSongs = libraryState.library?.tracks.orEmpty(),
                    hasArtistBios = hasArtistBios,
                    pinnedAlbum = state.album?.album?.id?.let { id ->
                        id in pinnedAlbumIds
                    } == true,
                    pinnedArtist = state.artist?.id?.let { id ->
                        id in pinnedArtistIds
                    } == true,
                    pinnedPlaylist = state.playlist?.playlist?.id?.let { id ->
                        id in pinnedPlaylistIds
                    } == true,
                    pinnedTrackIds = pinnedSongIds,
                    onTogglePin = pinActionsViewModel::setPinned,
                    onToggleTrackPin = { track ->
                        val id = track.id ?: return@DetailScreen
                        pinActionsViewModel.setPinned(
                            Pin(
                                kind = Pin.KIND_SONG,
                                id = id,
                                name = track.name,
                                subtitle = track.artistNames,
                                cover = track.cover,
                            ),
                            id !in pinnedSongIds,
                        )
                    },
                    onToggleTrackSaved = toggleTrackFavorite,
                    onToggleAlbumSaved = { album ->
                        val id = album.id
                        if (id != null) {
                            val saved = libraryState.library?.albums?.any { it.id == id } == true
                            libraryActionsViewModel.setAlbumSaved(id, !saved, album.name)
                        }
                    },
                    onToggleArtistSaved = { artist ->
                        val id = artist.id
                        if (id != null) {
                            val saved = libraryState.library?.artists?.any { it.id == id } == true
                            libraryActionsViewModel.setArtistSaved(id, !saved, artist.name)
                        }
                    },
                    onRenamePlaylist = { playlist ->
                        renamePlaylistId = playlist.id
                        renamePlaylistName = playlist.name
                    },
                    onDeletePlaylist = { playlist ->
                        val id = playlist.id
                        if (id != null) {
                            libraryActionsViewModel.deletePlaylist(id)
                        }
                    },
                    onTogglePlaylistVisibility = { playlist ->
                        val id = playlist.id
                        if (id != null) {
                            libraryActionsViewModel.setPlaylistPublic(
                                playlistId = id,
                                isPublic = !playlist.isPublic,
                                name = playlist.name,
                            )
                        }
                    },
                    onChangePlaylistCover = if (canEditPlaylistCover) {
                        requestPlaylistCover
                    } else {
                        null
                    },
                    onResetPlaylistCover = if (canEditPlaylistCover) {
                        { playlist ->
                            val id = playlist.id
                            if (id != null) {
                                libraryActionsViewModel.resetPlaylistCover(id, playlist.name)
                            }
                        }
                    } else {
                        null
                    },
                    onEditSmartRules = if (canEditSmartPlaylists) {
                        { playlist ->
                            val id = playlist.id
                            if (id != null) {
                                navController.navigate(SonoraRoutes.smartPlaylist(id)) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    } else {
                        null
                    },
                    smartConverts = libraryState.smartConverts,
                    onMoveTrack = if (canReorderPlaylist) {
                        { from, to ->
                            val playlistId = state.playlist?.playlist?.id
                            val tracks = state.playlist?.tracks
                            if (playlistId != null && tracks != null) {
                                libraryActionsViewModel.moveTrackInPlaylist(
                                    playlistId = playlistId,
                                    tracks = tracks,
                                    from = from,
                                    to = to,
                                )
                            }
                        }
                    } else {
                        null
                    },
                    onSavePlaylist = { playlist ->
                        val id = playlist.id
                        if (id != null) {
                            val saved = libraryState.library?.playlists?.any { it.id == id } == true
                            libraryActionsViewModel.setPlaylistSaved(id, !saved, playlist.name)
                        }
                    },
                    onRemoveTrackFromPlaylist = { playlistId, track ->
                        val trackId = track.id
                        if (trackId != null) {
                            libraryActionsViewModel.removeTrackFromPlaylist(
                                playlistId = playlistId,
                                trackId = trackId,
                                name = track.name,
                            )
                        }
                    },
                    onAddTrackToPlaylist = { track ->
                        libraryActionsViewModel.requestAddToPlaylist(track)
                    },
                    onShowSongDetails = { track ->
                        val id = track.id
                        if (id != null) {
                            navController.navigate(SonoraRoutes.detail(DetailKind.Song, id))
                        }
                    },
                    onStartRadio = if (canStartCollectionRadio) {
                        { seed, id -> playbackViewModel.startRadio(seed, id) }
                    } else {
                        null
                    },
                    onPlayFrom = { track, moment ->
                        playbackViewModel.playFrom(track, moment)
                    },
                    downloads = downloadActions,
                    onDownloadAll = if (canDownload) {
                        { tracks -> downloadsViewModel.downloadAll(tracks) }
                    } else {
                        null
                    },
                    onLikeComment = if (canLikeComments) {
                        { comment, liked -> detailViewModel.setCommentLiked(comment, liked) }
                    } else {
                        null
                    },
                    onPostComment = if (canWriteComments) {
                        { body, parent ->
                            detailViewModel.postComment(body, parent, commentMoment)
                        }
                    } else {
                        null
                    },
                    onDeleteComment = if (canWriteComments) {
                        { comment -> detailViewModel.deleteComment(comment) }
                    } else {
                        null
                    },
                    onFindPublicCover = { detailViewModel.findPublicCover() },
                    onUploadPublicCover = { path -> detailViewModel.uploadPublicCover(path) },
                    onUsePublicCover = { detailViewModel.usePublicCover() },
                    listenerId = listenerId,
                    postingComment = state.postingComment,
                    commentRefused = state.commentRefused,
                    repostedIds = repostedIds,
                    onToggleRepost = if (canRepost) {
                        { track -> track.id?.let(repostsViewModel::toggle) }
                    } else {
                        null
                    },
                    onFindByIsrc = if (canIsrcLookup) {
                        { code ->
                            isrcResults = emptyList()
                            isrcLoading = true
                            isrcQuery = code
                        }
                    } else {
                        null
                    },
                )
            }
            composable(
                route = SonoraRoutes.FOLDER,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                ),
            ) {
                val id = it.arguments?.getString("id").orEmpty()
                val folder = remember(libraryState.outline, id) {
                    findFolder(libraryState.outline, id)
                }
                FolderScreen(
                    folder = folder,
                    playlists = libraryState.library?.playlists.orEmpty(),
                    onBack = navController::navigateUp,
                    onOpenPlaylist = { playlistId ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, playlistId))
                    },
                    onOpenFolder = { folderId ->
                        navController.navigate(SonoraRoutes.folder(folderId))
                    },
                    onRenameFolder = if (canEditFolders) {
                        { entry ->
                            renameFolderId = entry.id
                            renameFolderName = entry.name
                        }
                    } else {
                        null
                    },
                    onDeleteFolder = if (canEditFolders) {
                        { entry ->
                            deleteFolderId = entry.id
                            deleteFolderName = entry.name
                        }
                    } else {
                        null
                    },
                    onCreateFolder = if (canEditFolders) {
                        {
                            createFolderParent = id
                            createFolderOpen = true
                        }
                    } else {
                        null
                    },
                    onMoveToFolder = if (canEditFolders) {
                        { kind, entryId ->
                            moveKind = kind
                            moveEntry = entryId
                            moveFrom = id
                        }
                    } else {
                        null
                    },
                )
            }
            composable(
                route = SonoraRoutes.SMART_PLAYLIST,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                ),
            ) {
                val id = it.arguments?.getString("id").orEmpty()
                val smartState by smartPlaylistViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(id) {
                    smartPlaylistViewModel.open(id)
                }
                SmartPlaylistScreen(
                    state = smartState,
                    onBack = navController::navigateUp,
                    onRetry = { smartPlaylistViewModel.open(id) },
                    onSave = { smartPlaylistViewModel.save() },
                    onNameChange = smartPlaylistViewModel::setName,
                    onModeChange = smartPlaylistViewModel::setMode,
                    onAddCondition = {
                        val vocabulary = smartState.vocabulary
                        if (vocabulary != null) {
                            smartPlaylistViewModel.setConditions(
                                smartState.rules.conditions + freshCondition(vocabulary),
                            )
                        }
                    },
                    onRemoveCondition = { index ->
                        smartPlaylistViewModel.setConditions(
                            smartState.rules.conditions.filterIndexed { at, _ -> at != index },
                        )
                    },
                    onChangeCondition = { index, condition ->
                        smartPlaylistViewModel.setConditions(
                            smartState.rules.conditions.mapIndexed { at, held ->
                                if (at == index) condition else held
                            },
                        )
                    },
                    onSortChange = smartPlaylistViewModel::setSort,
                    onOrderChange = smartPlaylistViewModel::setOrder,
                    onLimitChange = smartPlaylistViewModel::setLimit,
                )
            }
            composable(SonoraRoutes.SMART_PLAYLIST_NEW) {
                val smartState by smartPlaylistViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    smartPlaylistViewModel.open(null)
                }
                SmartPlaylistScreen(
                    state = smartState,
                    onBack = navController::navigateUp,
                    onRetry = { smartPlaylistViewModel.open(null) },
                    onSave = { smartPlaylistViewModel.save() },
                    onNameChange = smartPlaylistViewModel::setName,
                    onModeChange = smartPlaylistViewModel::setMode,
                    onAddCondition = {
                        val vocabulary = smartState.vocabulary
                        if (vocabulary != null) {
                            smartPlaylistViewModel.setConditions(
                                smartState.rules.conditions + freshCondition(vocabulary),
                            )
                        }
                    },
                    onRemoveCondition = { index ->
                        smartPlaylistViewModel.setConditions(
                            smartState.rules.conditions.filterIndexed { at, _ -> at != index },
                        )
                    },
                    onChangeCondition = { index, condition ->
                        smartPlaylistViewModel.setConditions(
                            smartState.rules.conditions.mapIndexed { at, held ->
                                if (at == index) condition else held
                            },
                        )
                    },
                    onSortChange = smartPlaylistViewModel::setSort,
                    onOrderChange = smartPlaylistViewModel::setOrder,
                    onLimitChange = smartPlaylistViewModel::setLimit,
                )
            }
            composable(SonoraRoutes.NEW_RELEASES) {
                val releasesViewModel: NewReleasesViewModel = viewModel()
                val releasesState by releasesViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    releasesViewModel.load()
                }
                NewReleasesScreen(
                    state = releasesState,
                    onBack = navController::navigateUp,
                    onRetry = { releasesViewModel.load() },
                    onToggleAppearances = releasesViewModel::toggleAppearances,
                    onOpenAlbum = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Album, id))
                    },
                )
            }
            composable(
                route = SonoraRoutes.USER,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val userId = entry.arguments?.getString("id").orEmpty()
                val profileViewModel: UserProfileViewModel = viewModel()
                val profileState by profileViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(userId) {
                    if (userId.isNotBlank()) profileViewModel.load(userId)
                }
                UserProfileScreen(
                    state = profileState,
                    onBack = navController::navigateUp,
                    onRetry = { profileViewModel.load(userId) },
                    onOpenPlaylist = { id ->
                        navController.navigate(SonoraRoutes.detail(DetailKind.Playlist, id))
                    },
                )
            }
            composable(SonoraRoutes.SESSIONS) {
                val sessionsViewModel: SessionsViewModel = viewModel()
                val sessionsState by sessionsViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    sessionsViewModel.pollWhileActive()
                }
                SessionsScreen(
                    state = sessionsState,
                    onBack = navController::navigateUp,
                    onCreate = sessionsViewModel::create,
                    onJoin = sessionsViewModel::join,
                    onLeave = sessionsViewModel::leave,
                    onKick = sessionsViewModel::kick,
                )
            }
            composable(SonoraRoutes.REMOTE_DEVICES) {
                val remoteViewModel: RemoteViewModel = viewModel()
                val remoteState by remoteViewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    remoteViewModel.pollWhileOpen()
                }
                RemoteDevicesScreen(
                    state = remoteState,
                    onBack = navController::navigateUp,
                    onToggleEnabled = remoteViewModel::setEnabled,
                    onTransfer = remoteViewModel::transfer,
                    onControl = remoteViewModel::control,
                    onStartJam = remoteViewModel::startJam,
                    onJoinJam = remoteViewModel::joinJam,
                    onLeaveJam = remoteViewModel::leaveJam,
                    onKickJam = remoteViewModel::kickJam,
                )
            }
        }
    }

    LaunchedEffect(isrcQuery) {
        val code = isrcQuery ?: return@LaunchedEffect
        isrcLoading = true
        isrcResults = runCatching { coreClient.tracksByIsrc(code) }.getOrDefault(emptyList())
        isrcLoading = false
    }

    if (isrcQuery != null) {
        val code = isrcQuery.orEmpty()
        AlertDialog(
            onDismissRequest = { isrcQuery = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.isrc_lookup_title, code)) },
            text = {
                when {
                    isrcLoading -> Text(stringResource(R.string.common_loading))
                    isrcResults.isEmpty() -> Text(stringResource(R.string.isrc_lookup_empty))
                    else -> Column {
                        isrcResults.forEach { track ->
                            TextButton(
                                onClick = {
                                    isrcQuery = null
                                    playbackViewModel.play(track)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = listOf(track.name, track.album, track.artistNames)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { isrcQuery = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (queueOpen) {
        val queueSnackbarHostState = remember { SnackbarHostState() }
        val undoLabel = stringResource(R.string.queue_undo)
        LaunchedEffect(Unit) {
            playbackViewModel.syncQueueNow()
        }
        val currentTrackId = playbackState.currentTrack?.id
        val isLiveStation = currentTrackId?.startsWith("station:") == true
        QueueSheet(
            queue = playbackState.queue,
            playing = playbackState.playing,
            contextLabel = playbackState.queueContextLabel,
            shuffleEnabled = playbackState.shuffleEnabled,
            repeatMode = playbackState.repeatMode,
            autoplay = settings.autoplay,
            canAutoplay = canStartRadio && !isLiveStation,
            autoplayAllowed = playbackState.repeatMode != PlaybackRepeatMode.ALL,
            snackbarHostState = queueSnackbarHostState,
            onToggleShuffle = {
                playbackViewModel.setShuffleEnabled(!playbackState.shuffleEnabled)
            },
            onCycleRepeat = playbackViewModel::cycleRepeatMode,
            onToggleAutoplay = {
                application.appSettings.setAutoplay(!settings.autoplay)
            },
            onSaveAsPlaylist = { saveQueueDialogOpen = true },
            onPlay = { occurrenceId ->
                playbackViewModel.playQueueOccurrence(occurrenceId)
                queueOpen = false
            },
            onMoveUp = { occurrenceId ->
                playbackViewModel.moveQueueOccurrence(occurrenceId, QueueMoveDirection.UP)
            },
            onMoveDown = { occurrenceId ->
                playbackViewModel.moveQueueOccurrence(occurrenceId, QueueMoveDirection.DOWN)
            },
            onMoveTo = playbackViewModel::moveQueueOccurrenceTo,
            onRemove = { occurrenceId ->
                val removed = playbackViewModel.removeQueueOccurrence(occurrenceId)
                if (removed != null) {
                    appScope.launch {
                        queueSnackbarHostState.currentSnackbarData?.dismiss()
                        val result = queueSnackbarHostState.showSnackbar(
                            message = context.getString(R.string.queue_removed, removed.track.name),
                            actionLabel = undoLabel,
                            withDismissAction = true,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            playbackViewModel.restoreRemovedQueueItem(removed)
                        }
                    }
                }
            },
            onClear = playbackViewModel::clearQueue,
            onDismiss = { queueOpen = false },
        )
    }

    if (saveQueueDialogOpen) {
        val defaultName = playbackState.queueContextLabel.orEmpty()
        NameDialog(
            title = stringResource(R.string.queue_save),
            label = stringResource(R.string.playlist_new_name),
            confirmLabel = stringResource(R.string.playlist_create),
            initialValue = defaultName,
            onConfirm = { name ->
                saveQueueDialogOpen = false
                val queue = playbackState.queue
                val currentIdx = queue.indexOfFirst { it.isCurrent }.coerceAtLeast(0)
                val tracks = queue.drop(currentIdx).map { it.track }
                if (tracks.isNotEmpty()) {
                    val created = application.localPlaylistStore.create(
                        name = name,
                        tracks = tracks,
                        sourceLabel = playbackState.queueContextLabel,
                    )
                    appScope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.queue_saved_playlist, created.name),
                        )
                    }
                }
            },
            onDismiss = { saveQueueDialogOpen = false },
        )
    }

    pickerTrack?.let { track ->
        AddToPlaylistSheet(
            track = track,
            playlists = playlists,
            onAddToPlaylist = libraryActionsViewModel::addToPlaylist,
            onCreatePlaylist = libraryActionsViewModel::createPlaylist,
            onDismiss = libraryActionsViewModel::dismissPicker,
        )
    }

    if (createPlaylistOpen) {
        NameDialog(
            title = stringResource(R.string.playlist_create),
            label = stringResource(R.string.playlist_new_name),
            confirmLabel = stringResource(R.string.playlist_create),
            onConfirm = { name ->
                createPlaylistOpen = false
                libraryActionsViewModel.createPlaylist(name)
            },
            onDismiss = { createPlaylistOpen = false },
        )
    }

    renamePlaylistId?.let { playlistId ->
        NameDialog(
            title = stringResource(R.string.playlist_rename),
            label = stringResource(R.string.playlist_new_name),
            confirmLabel = stringResource(R.string.playlist_rename),
            initialValue = renamePlaylistName,
            onConfirm = { name ->
                renamePlaylistId = null
                libraryActionsViewModel.renamePlaylist(playlistId, name)
            },
            onDismiss = { renamePlaylistId = null },
        )
    }

    if (createFolderOpen) {
        NameDialog(
            title = stringResource(R.string.folder_create),
            label = stringResource(R.string.folder_name),
            confirmLabel = stringResource(R.string.folder_create),
            onConfirm = { name ->
                createFolderOpen = false
                libraryActionsViewModel.createFolder(name, createFolderParent)
            },
            onDismiss = { createFolderOpen = false },
        )
    }

    renameFolderId?.let { folderId ->
        NameDialog(
            title = stringResource(R.string.folder_rename),
            label = stringResource(R.string.folder_name),
            confirmLabel = stringResource(R.string.folder_rename),
            initialValue = renameFolderName,
            onConfirm = { name ->
                renameFolderId = null
                libraryActionsViewModel.renameFolder(folderId, name)
            },
            onDismiss = { renameFolderId = null },
        )
    }

    deleteFolderId?.let { folderId ->
        AlertDialog(
            onDismissRequest = { deleteFolderId = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.folder_delete)) },
            text = { Text(stringResource(R.string.folder_delete_confirm, deleteFolderName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteFolderId = null
                        libraryActionsViewModel.deleteFolder(folderId)
                    },
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteFolderId = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    moveEntry?.let { entry ->
        MoveToFolderSheet(
            folders = moveTargets,
            onMove = { folder, folderName ->
                val kind = moveKind
                moveKind = null
                moveEntry = null
                moveFrom = null
                if (kind != null) {
                    libraryActionsViewModel.moveToFolder(kind, entry, folder, folderName)
                }
            },
            onDismiss = {
                moveKind = null
                moveEntry = null
                moveFrom = null
            },
        )
    }

    stationEditor?.let { editor ->
        StationEditorDialog(
            title = stringResource(
                if (editor.station == null) {
                    R.string.station_new_title
                } else {
                    R.string.station_edit_title
                },
            ),
            initial = editor.draft,
            onConfirm = { draft ->
                val station = editor.station
                stationEditor = null
                if (station == null) {
                    stationsViewModel.add(draft)
                } else {
                    stationsViewModel.edit(station, draft)
                }
            },
            onDismiss = { stationEditor = null },
        )
    }
}

/**
 * The station the listener is adding or changing.
 *
 * A station of the app's own is changed where it is kept, and a station of the provider's
 * server is changed there, so the editor holds the one that was chosen.
 */
private data class StationEditor(
    /** The station being changed, or nothing when a new one is made. */
    val station: Station?,
    /** What the editor starts with. */
    val draft: StationDraft,
)

private data class NotificationPermissionState(
    val required: Boolean,
    val allowed: Boolean,
    val request: () -> Unit,
)

@Composable
private fun rememberNotificationPermission(): NotificationPermissionState {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var requested by rememberSaveable { mutableStateOf(false) }
    var allowed by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            } else {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED &&
                    NotificationManagerCompat.from(context).areNotificationsEnabled()
            },
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        requested = true
        allowed = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val request: () -> Unit = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        } else if (
            requested &&
            activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        ) {
            activity.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                },
            )
        } else {
            requested = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !allowed
        ) {
            request()
        }
    }

    return NotificationPermissionState(
        required = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
        allowed = allowed,
        request = request,
    )
}

/** The permission the app needs to read the songs on the device. */
private data class LocalAudioPermissionState(
    val required: Boolean,
    val allowed: Boolean,
    val request: () -> Unit,
)

/**
 * The permission the app asks for before it reads the songs on the device.
 *
 * The permission is asked for when the listener chooses their own music in Settings, since
 * a device that never reads its own files has no reason to ask for it.
 */
@Composable
private fun rememberLocalAudioPermission(): LocalAudioPermissionState {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(LocalAudioPermission.granted(context))
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        allowed = granted
    }

    return LocalAudioPermissionState(
        required = true,
        allowed = allowed,
        request = {
            launcher.launch(LocalAudioPermission.name)
        },
    )
}

/**
 * The activity a context belongs to.
 *
 * Compose hands out a themed wrapper rather than the activity itself, so the
 * wrapper is unwrapped to find the window that has to be opened again.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
