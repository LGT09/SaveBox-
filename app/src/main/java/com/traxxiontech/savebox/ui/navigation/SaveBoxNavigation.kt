package com.traxxiontech.savebox.ui.navigation

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.traxxiontech.savebox.data.local.DownloadEntity
import com.traxxiontech.savebox.data.remote.AdminTelemetryRepository
import com.traxxiontech.savebox.data.remote.AnnouncementsRepository
import com.traxxiontech.savebox.data.remote.PopOfferAd
import com.traxxiontech.savebox.data.remote.UpdatesNotificationHelper
import com.traxxiontech.savebox.i18n.AppStrings
import com.traxxiontech.savebox.i18n.LocalAppStrings
import com.traxxiontech.savebox.model.MediaType
import com.traxxiontech.savebox.ui.components.AnimatedAuroraBackdrop
import com.traxxiontech.savebox.ui.components.CustomPopOfferDialog
import com.traxxiontech.savebox.ui.components.RewardedDownloadPassDialog
import com.traxxiontech.savebox.ui.screens.AboutDeveloperScreen
import com.traxxiontech.savebox.ui.screens.AdminAnalyticsScreen
import com.traxxiontech.savebox.ui.screens.AdminBroadcastScreen
import com.traxxiontech.savebox.ui.screens.AdminConsoleHubScreen
import com.traxxiontech.savebox.ui.screens.AdminPopAdsScreen
import com.traxxiontech.savebox.ui.screens.AudioPlayerScreen
import com.traxxiontech.savebox.ui.screens.BackgroundSettingsScreen
import com.traxxiontech.savebox.ui.screens.BrowserScreen
import com.traxxiontech.savebox.ui.screens.DownloadSettingsScreen
import com.traxxiontech.savebox.ui.screens.FavoritesScreen
import com.traxxiontech.savebox.ui.screens.FileManagerScreen
import com.traxxiontech.savebox.ui.screens.HomeScreen
import com.traxxiontech.savebox.ui.screens.LanguageSelectionScreen
import com.traxxiontech.savebox.ui.screens.LanguageSettingsScreen
import com.traxxiontech.savebox.ui.screens.LibraryScreen
import com.traxxiontech.savebox.ui.screens.MiniAudioPlayerBar
import com.traxxiontech.savebox.ui.screens.PhotoViewerScreen
import com.traxxiontech.savebox.ui.screens.PlaybackSettingsScreen
import com.traxxiontech.savebox.ui.screens.PrivacyPolicyGateScreen
import com.traxxiontech.savebox.ui.screens.PrivacyPolicyScreen
import com.traxxiontech.savebox.ui.screens.QueueScreen
import com.traxxiontech.savebox.ui.screens.RecentDownloadsScreen
import com.traxxiontech.savebox.ui.screens.SearchScreen
import com.traxxiontech.savebox.ui.screens.SettingsScreen
import com.traxxiontech.savebox.ui.screens.SplashScreen
import com.traxxiontech.savebox.ui.screens.StatusSaverScreen
import com.traxxiontech.savebox.ui.screens.StorageBackupSettingsScreen
import com.traxxiontech.savebox.ui.screens.ThemeSettingsScreen
import com.traxxiontech.savebox.ui.screens.UpdatesAndAdminScreen
import com.traxxiontech.savebox.ui.screens.VaultStatsScreen
import com.traxxiontech.savebox.ui.screens.VideoPlayerScreen
import com.traxxiontech.savebox.ui.screens.attemptSilentGoogleSignIn
import com.traxxiontech.savebox.ui.screens.ensureFirebaseInitialized
import com.traxxiontech.savebox.ui.theme.LocalSaveBoxGlassTokens
import com.traxxiontech.savebox.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable
sealed interface SaveBoxRoute {
    @Serializable data object Home : SaveBoxRoute
    @Serializable data object Browser : SaveBoxRoute
    @Serializable data object Library : SaveBoxRoute
    @Serializable data object Search : SaveBoxRoute
    @Serializable data object StatusSaver : SaveBoxRoute
    @Serializable data object FileManager : SaveBoxRoute
    @Serializable data object Settings : SaveBoxRoute
    @Serializable data object RecentDownloads : SaveBoxRoute
    @Serializable data object Favorites : SaveBoxRoute
    @Serializable data object VaultStats : SaveBoxRoute
    @Serializable data object ThemeSettings : SaveBoxRoute
    @Serializable data object LanguageSettings : SaveBoxRoute
    @Serializable data object BackgroundSettings : SaveBoxRoute
    @Serializable data object DownloadSettings : SaveBoxRoute
    @Serializable data object PlaybackSettings : SaveBoxRoute
    @Serializable data object StorageBackupSettings : SaveBoxRoute
    @Serializable data object AboutDeveloper : SaveBoxRoute
    @Serializable data object UpdatesAndAdmin : SaveBoxRoute
    @Serializable data object AdminConsole : SaveBoxRoute
    @Serializable data object AdminAnalytics : SaveBoxRoute
    @Serializable data object AdminBroadcast : SaveBoxRoute
    @Serializable data object AdminPopAds : SaveBoxRoute
    @Serializable data object PrivacyPolicy : SaveBoxRoute
    @Serializable data object Queue : SaveBoxRoute
    @Serializable data object AudioPlayer : SaveBoxRoute
    @Serializable data class VideoPlayer(val downloadId: Long) : SaveBoxRoute
    @Serializable data class PhotoViewer(val downloadId: Long) : SaveBoxRoute
}

private data class NavTab(
    val route: SaveBoxRoute,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopTabs = listOf(
    NavTab(SaveBoxRoute.Home, Icons.Filled.Home, Icons.Outlined.Home),
    NavTab(SaveBoxRoute.Browser, Icons.Filled.Public, Icons.Outlined.Public),
    NavTab(SaveBoxRoute.Library, Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    NavTab(SaveBoxRoute.Search, Icons.Filled.Search, Icons.Outlined.Search),
    NavTab(SaveBoxRoute.Settings, Icons.Filled.Settings, Icons.Outlined.Settings)
)

private fun localizedTabLabel(route: SaveBoxRoute, strings: AppStrings): String = when (route) {
    SaveBoxRoute.Home -> strings.navHome
    SaveBoxRoute.Browser -> strings.navBrowser
    SaveBoxRoute.Library -> strings.navLibrary
    SaveBoxRoute.Search -> strings.navSearch
    SaveBoxRoute.Settings -> strings.navSettings
    else -> ""
}

@Composable
fun SaveBoxRootShell(
    viewModel: MainViewModel,
    sharedUrlFromIntent: String?,
    onConsumedSharedUrl: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var showSplash by remember { mutableStateOf(true) }

    LaunchedEffect(
        sharedUrlFromIntent,
        settings.isLoaded,
        settings.hasSelectedLanguage,
        settings.hasAcceptedPrivacyPolicy
    ) {
        if (!sharedUrlFromIntent.isNullOrBlank() && settings.isLoaded) {
            showSplash = false
            if (settings.hasSelectedLanguage && settings.hasAcceptedPrivacyPolicy) {
                viewModel.pasteAndFetch(sharedUrlFromIntent)
                onConsumedSharedUrl()
            } else {
                viewModel.updateUrlInput(sharedUrlFromIntent)
                onConsumedSharedUrl()
            }
        }
    }

    val gateState = when {
        showSplash -> 0
        !settings.isLoaded -> 1
        !settings.hasSelectedLanguage -> 2
        !settings.hasAcceptedPrivacyPolicy -> 3
        else -> 4
    }

    AnimatedContent(
        targetState = gateState,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "root_gate_transition"
    ) { state ->
        when (state) {
            0 -> SplashScreen(onSplashFinished = { showSplash = false })
            1 -> AnimatedAuroraBackdrop { Box(modifier = Modifier.fillMaxSize()) }
            2 -> LanguageSelectionScreen(
                initialLanguage = settings.language,
                onLanguagePreview = { lang -> viewModel.setLanguage(lang.storedKey) },
                onConfirmLanguage = { lang -> viewModel.selectInitialLanguage(lang.storedKey) }
            )
            3 -> PrivacyPolicyGateScreen(
                onAccept = { viewModel.acceptPrivacyPolicy() },
                onDecline = { (context as? Activity)?.finish() }
            )
            else -> SaveBoxMainApp(viewModel = viewModel)
        }
    }
}

@Composable
private fun SaveBoxMainApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = LocalAppStrings.current
    val glassTokens = LocalSaveBoxGlassTokens.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val authScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val completedDownloads by viewModel.completedDownloads.collectAsStateWithLifecycle()
    val transientPlayTarget by viewModel.transientPlayTarget.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val audioState by viewModel.audioPlayerState.collectAsStateWithLifecycle()
    val showRewardedAdDialog by viewModel.showRewardedAdDialog.collectAsStateWithLifecycle()

    val firebaseConfigured = remember(context) { ensureFirebaseInitialized(context) }
    var currentAuthUser by remember(firebaseConfigured) {
        mutableStateOf(if (firebaseConfigured) Firebase.auth.currentUser else null)
    }
    DisposableEffect(firebaseConfigured) {
        if (!firebaseConfigured) return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentAuthUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val startupPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            results[Manifest.permission.READ_MEDIA_AUDIO] == true
        ) {
            viewModel.onAudioPermissionGranted()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val missing = buildList {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.READ_MEDIA_AUDIO)
                }
            }
            if (missing.isNotEmpty()) {
                startupPermissionsLauncher.launch(missing.toTypedArray())
            }
        }
        attemptSilentGoogleSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = authScope
        )
    }

    val notificationsEnabledLatest by rememberUpdatedState(settings.notificationsEnabled)
    val lastNotifiedMsLatest by rememberUpdatedState(settings.lastNotifiedAnnouncementMs)
    val lastDismissedPopAdMsLatest by rememberUpdatedState(settings.lastDismissedPopAdMs)
    val announcementsRepo = remember(context, firebaseConfigured) {
        if (firebaseConfigured) runCatching { AnnouncementsRepository(context) }.getOrNull() else null
    }
    val adminTelemetryRepo = remember(context, firebaseConfigured) {
        if (firebaseConfigured) runCatching { AdminTelemetryRepository(context) }.getOrNull() else null
    }
    val appVersionLabel = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    // Session & time-in-app foreground tracking
    var isForeground by remember { mutableStateOf(true) }
    var lastForegroundCheckpointMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isForeground = true
                    lastForegroundCheckpointMs = System.currentTimeMillis()
                    viewModel.recordSessionStart()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    val now = System.currentTimeMillis()
                    val delta = (now - lastForegroundCheckpointMs).coerceIn(0L, 120_000L)
                    lastForegroundCheckpointMs = now
                    isForeground = false
                    if (delta > 1_000L) {
                        viewModel.recordTimeInApp(delta)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isForeground) {
        while (isForeground) {
            delay(30_000L)
            val now = System.currentTimeMillis()
            val delta = (now - lastForegroundCheckpointMs).coerceIn(0L, 60_000L)
            lastForegroundCheckpointMs = now
            if (delta > 0L) {
                viewModel.recordTimeInApp(delta)
            }
        }
    }

    LaunchedEffect(
        currentAuthUser?.uid,
        settings.localDownloadsCount,
        settings.localSessionsCount,
        settings.localTimeInAppMs / 30_000L
    ) {
        val repo = adminTelemetryRepo ?: return@LaunchedEffect
        if (currentAuthUser == null) return@LaunchedEffect
        runCatching {
            repo.syncOwnMetrics(
                localDownloadsCount = settings.localDownloadsCount,
                localTimeInAppMs = settings.localTimeInAppMs,
                localSessionsCount = settings.localSessionsCount,
                appVersion = appVersionLabel
            )
        }
    }

    // Observe admin announcements / version notifications
    LaunchedEffect(currentAuthUser?.uid) {
        val repo = announcementsRepo ?: return@LaunchedEffect
        if (currentAuthUser == null) return@LaunchedEffect
        try {
            repo.observePublishedAnnouncements().collect { list ->
                val latest = list.firstOrNull { it.published } ?: return@collect
                val ts = latest.effectiveTimestampMs()
                if (ts > 0L && ts > lastNotifiedMsLatest) {
                    if (notificationsEnabledLatest) {
                        UpdatesNotificationHelper.notifyAnnouncement(context, latest)
                    }
                    viewModel.setLastNotifiedAnnouncementMs(ts)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Silent background listener
        }
    }

    // Observe custom pop-up special offer ads posted by traxxiontech@gmail.com
    var activePopOffer by remember { mutableStateOf<PopOfferAd?>(null) }
    var lastShownOfferId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentAuthUser?.uid) {
        val repo = adminTelemetryRepo
        if (repo == null || currentAuthUser == null) {
            activePopOffer = null
            return@LaunchedEffect
        }
        try {
            repo.observeActivePopAds().collect { offers ->
                val latest = offers.firstOrNull { it.active } ?: return@collect
                val ts = latest.effectiveTimestampMs()
                val shouldShow = (ts > 0L && ts > lastDismissedPopAdMsLatest) ||
                    (ts == 0L && latest.id.isNotBlank() && latest.id != lastShownOfferId)
                if (shouldShow) {
                    lastShownOfferId = latest.id
                    activePopOffer = latest
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Silent background listener
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val isTopLevelTab =
        backStackEntry?.destination?.hasRoute<SaveBoxRoute.Home>() == true ||
            backStackEntry?.destination?.hasRoute<SaveBoxRoute.Browser>() == true ||
            backStackEntry?.destination?.hasRoute<SaveBoxRoute.Library>() == true ||
            backStackEntry?.destination?.hasRoute<SaveBoxRoute.Search>() == true ||
            backStackEntry?.destination?.hasRoute<SaveBoxRoute.Settings>() == true ||
            backStackEntry?.destination?.hasRoute<SaveBoxRoute.FileManager>() == true

    val isVideoScreen = backStackEntry?.destination?.hasRoute<SaveBoxRoute.VideoPlayer>() == true
    val isPhotoScreen = backStackEntry?.destination?.hasRoute<SaveBoxRoute.PhotoViewer>() == true
    val showNavigationChrome = isTopLevelTab || backStackEntry == null

    fun playMediaEntity(item: DownloadEntity) {
        when (MediaType.fromString(item.mediaType)) {
            MediaType.AUDIO -> {
                viewModel.playAudioTrack(item)
                navController.navigate(SaveBoxRoute.AudioPlayer)
            }
            MediaType.VIDEO -> {
                if (item.id <= 0L) {
                    viewModel.setTransientPlayTarget(item)
                }
                navController.navigate(SaveBoxRoute.VideoPlayer(item.id))
            }
            MediaType.IMAGE -> {
                navController.navigate(SaveBoxRoute.PhotoViewer(item.id))
            }
        }
    }

    fun navigateToTab(route: SaveBoxRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openInAppBrowser(url: String) {
        viewModel.requestBrowserNavigate(url)
        navigateToTab(SaveBoxRoute.Browser)
    }

    AnimatedAuroraBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp && showNavigationChrome

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = backStackEntry?.destination?.hasRoute(tab.route::class) == true
                            val tabLabel = localizedTabLabel(tab.route, strings)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tabLabel
                                    )
                                },
                                label = { Text(tabLabel) }
                            )
                        }
                        val filesSelected = backStackEntry?.destination?.hasRoute<SaveBoxRoute.FileManager>() == true
                        NavigationRailItem(
                            selected = filesSelected,
                            onClick = { navigateToTab(SaveBoxRoute.FileManager) },
                            icon = {
                                Icon(
                                    imageVector = if (filesSelected) Icons.Filled.FolderOpen else Icons.Outlined.FolderOpen,
                                    contentDescription = strings.navFiles
                                )
                            },
                            label = { Text(strings.navFiles) }
                        )
                    }
                }

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = if (isVideoScreen || isPhotoScreen) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showNavigationChrome) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.Transparent)
                            ) {
                                if (audioState.currentTrack != null) {
                                    MiniAudioPlayerBar(
                                        viewModel = viewModel,
                                        onOpenFullPlayer = { navController.navigate(SaveBoxRoute.AudioPlayer) }
                                    )
                                }
                                if (!useRail) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .windowInsetsPadding(WindowInsets.navigationBars)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(30.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                        tonalElevation = 8.dp,
                                        shadowElevation = 12.dp,
                                        border = BorderStroke(
                                            1.dp,
                                            glassTokens.borderHighlight
                                        )
                                    ) {
                                        NavigationBar(
                                            containerColor = Color.Transparent,
                                            windowInsets = WindowInsets(0, 0, 0, 0)
                                        ) {
                                            TopTabs.forEach { tab ->
                                                val selected = backStackEntry?.destination?.hasRoute(tab.route::class) == true
                                                val tabLabel = localizedTabLabel(tab.route, strings)
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { navigateToTab(tab.route) },
                                                    icon = {
                                                        Icon(
                                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = tabLabel
                                                        )
                                                    },
                                                    label = { Text(tabLabel, maxLines = 1) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = SaveBoxRoute.Home
                        ) {
                            composable<SaveBoxRoute.Home> {
                                HomeScreen(
                                    viewModel = viewModel,
                                    onOpenQueue = { navController.navigate(SaveBoxRoute.Queue) },
                                    onOpenSearch = { scope ->
                                        viewModel.setSearchScope(scope)
                                        navigateToTab(SaveBoxRoute.Search)
                                    },
                                    onOpenLibrary = { navigateToTab(SaveBoxRoute.Library) },
                                    onOpenRecentDownloads = { navController.navigate(SaveBoxRoute.RecentDownloads) },
                                    onOpenFavorites = { navController.navigate(SaveBoxRoute.Favorites) },
                                    onOpenVaultStats = { navController.navigate(SaveBoxRoute.VaultStats) },
                                    onOpenFileManager = { navController.navigate(SaveBoxRoute.FileManager) },
                                    onOpenPrivacyPolicy = { navController.navigate(SaveBoxRoute.PrivacyPolicy) },
                                    onOpenBrowser = { navigateToTab(SaveBoxRoute.Browser) },
                                    onOpenUpdates = { navController.navigate(SaveBoxRoute.UpdatesAndAdmin) }
                                )
                            }

                            composable<SaveBoxRoute.Browser> {
                                BrowserScreen(
                                    viewModel = viewModel,
                                    onAnalyzePageUrl = { url ->
                                        navigateToTab(SaveBoxRoute.Home)
                                        viewModel.pasteAndFetch(url)
                                    }
                                )
                            }

                            composable<SaveBoxRoute.Library> {
                                LibraryScreen(
                                    viewModel = viewModel,
                                    onPlayMedia = { playMediaEntity(it) },
                                    onOpenFileManager = { navController.navigate(SaveBoxRoute.FileManager) }
                                )
                            }

                            composable<SaveBoxRoute.Search> {
                                SearchScreen(
                                    viewModel = viewModel,
                                    onPlayStreamAudio = { stream ->
                                        viewModel.playAudioTrack(stream, listOf(stream))
                                        navController.navigate(SaveBoxRoute.AudioPlayer)
                                    },
                                    onPlayStreamVideo = { stream ->
                                        viewModel.setTransientPlayTarget(stream)
                                        navController.navigate(SaveBoxRoute.VideoPlayer(stream.id))
                                    },
                                    onPlayLocal = { playMediaEntity(it) }
                                )
                            }

                            composable<SaveBoxRoute.RecentDownloads> {
                                BackHandler { navController.popBackStack() }
                                RecentDownloadsScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() },
                                    onPlayMedia = { playMediaEntity(it) },
                                    onOpenLibrary = { navigateToTab(SaveBoxRoute.Library) },
                                    onOpenSearch = { scope ->
                                        viewModel.setSearchScope(scope)
                                        navigateToTab(SaveBoxRoute.Search)
                                    }
                                )
                            }

                            composable<SaveBoxRoute.Favorites> {
                                BackHandler { navController.popBackStack() }
                                FavoritesScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() },
                                    onPlayMedia = { playMediaEntity(it) }
                                )
                            }

                            composable<SaveBoxRoute.VaultStats> {
                                BackHandler { navController.popBackStack() }
                                VaultStatsScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() },
                                    onOpenQueue = { navController.navigate(SaveBoxRoute.Queue) },
                                    onOpenFileManager = { navController.navigate(SaveBoxRoute.FileManager) }
                                )
                            }

                            composable<SaveBoxRoute.StatusSaver> {
                                BackHandler { navigateToTab(SaveBoxRoute.Home) }
                                StatusSaverScreen(viewModel = viewModel)
                            }

                            composable<SaveBoxRoute.FileManager> {
                                BackHandler { navController.popBackStack() }
                                FileManagerScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() },
                                    onPlayMedia = { playMediaEntity(it) }
                                )
                            }

                            composable<SaveBoxRoute.Settings> {
                                SettingsScreen(
                                    viewModel = viewModel,
                                    onOpenThemeSettings = { navController.navigate(SaveBoxRoute.ThemeSettings) },
                                    onOpenLanguageSettings = { navController.navigate(SaveBoxRoute.LanguageSettings) },
                                    onOpenBackgroundSettings = { navController.navigate(SaveBoxRoute.BackgroundSettings) },
                                    onOpenDownloadSettings = { navController.navigate(SaveBoxRoute.DownloadSettings) },
                                    onOpenPlaybackSettings = { navController.navigate(SaveBoxRoute.PlaybackSettings) },
                                    onOpenStorageBackupSettings = { navController.navigate(SaveBoxRoute.StorageBackupSettings) },
                                    onOpenAboutDeveloper = { navController.navigate(SaveBoxRoute.AboutDeveloper) },
                                    onOpenPrivacyPolicy = { navController.navigate(SaveBoxRoute.PrivacyPolicy) },
                                    onOpenUpdates = { navController.navigate(SaveBoxRoute.UpdatesAndAdmin) }
                                )
                            }

                            composable<SaveBoxRoute.ThemeSettings> {
                                BackHandler { navController.popBackStack() }
                                ThemeSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                            }

                            composable<SaveBoxRoute.LanguageSettings> {
                                BackHandler { navController.popBackStack() }
                                LanguageSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                            }

                            composable<SaveBoxRoute.BackgroundSettings> {
                                BackHandler { navController.popBackStack() }
                                BackgroundSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                            }

                            composable<SaveBoxRoute.DownloadSettings> {
                                BackHandler { navController.popBackStack() }
                                DownloadSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                            }

                            composable<SaveBoxRoute.PlaybackSettings> {
                                BackHandler { navController.popBackStack() }
                                PlaybackSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                            }

                            composable<SaveBoxRoute.StorageBackupSettings> {
                                BackHandler { navController.popBackStack() }
                                StorageBackupSettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                            }

                            composable<SaveBoxRoute.AboutDeveloper> {
                                BackHandler { navController.popBackStack() }
                                AboutDeveloperScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenInAppBrowser = { url -> openInAppBrowser(url) }
                                )
                            }

                            composable<SaveBoxRoute.UpdatesAndAdmin> {
                                BackHandler { navController.popBackStack() }
                                UpdatesAndAdminScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenUrl = { url -> openInAppBrowser(url) },
                                    onOpenAdminConsole = { navController.navigate(SaveBoxRoute.AdminConsole) },
                                    onOpenAdminAnalytics = { navController.navigate(SaveBoxRoute.AdminAnalytics) },
                                    onOpenAdminBroadcasts = { navController.navigate(SaveBoxRoute.AdminBroadcast) },
                                    onOpenAdminPopAds = { navController.navigate(SaveBoxRoute.AdminPopAds) },
                                    onNotifyUserMessage = { msg -> viewModel.showMessage(msg) }
                                )
                            }

                            composable<SaveBoxRoute.AdminConsole> {
                                BackHandler { navController.popBackStack() }
                                AdminConsoleHubScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenAnalytics = { navController.navigate(SaveBoxRoute.AdminAnalytics) },
                                    onOpenBroadcasts = { navController.navigate(SaveBoxRoute.AdminBroadcast) },
                                    onOpenPopAds = { navController.navigate(SaveBoxRoute.AdminPopAds) },
                                    onNotifyUserMessage = { msg -> viewModel.showMessage(msg) }
                                )
                            }

                            composable<SaveBoxRoute.AdminAnalytics> {
                                BackHandler { navController.popBackStack() }
                                AdminAnalyticsScreen(
                                    onBack = { navController.popBackStack() },
                                    onNotifyUserMessage = { msg -> viewModel.showMessage(msg) }
                                )
                            }

                            composable<SaveBoxRoute.AdminBroadcast> {
                                BackHandler { navController.popBackStack() }
                                AdminBroadcastScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenUrl = { url -> openInAppBrowser(url) },
                                    onNotifyUserMessage = { msg -> viewModel.showMessage(msg) }
                                )
                            }

                            composable<SaveBoxRoute.AdminPopAds> {
                                BackHandler { navController.popBackStack() }
                                AdminPopAdsScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenUrl = { url -> openInAppBrowser(url) },
                                    onNotifyUserMessage = { msg -> viewModel.showMessage(msg) }
                                )
                            }

                            composable<SaveBoxRoute.PrivacyPolicy> {
                                BackHandler { navController.popBackStack() }
                                PrivacyPolicyScreen(
                                    acceptedAt = settings.privacyPolicyAcceptedAt,
                                    policyVersion = settings.privacyPolicyVersion,
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable<SaveBoxRoute.Queue> {
                                BackHandler { navController.popBackStack() }
                                QueueScreen(
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() },
                                    onPlayMedia = { playMediaEntity(it) }
                                )
                            }

                            composable<SaveBoxRoute.AudioPlayer> {
                                BackHandler { navController.popBackStack() }
                                AudioPlayerScreen(
                                    viewModel = viewModel,
                                    onClose = { navController.popBackStack() }
                                )
                            }

                            composable<SaveBoxRoute.VideoPlayer> { entry ->
                                val route = entry.toRoute<SaveBoxRoute.VideoPlayer>()
                                val videoList = completedDownloads.filter { it.mediaType == MediaType.VIDEO.name }
                                val target = videoList.firstOrNull { it.id == route.downloadId }
                                    ?: completedDownloads.firstOrNull { it.id == route.downloadId }
                                    ?: transientPlayTarget?.takeIf { it.id == route.downloadId }

                                if (target != null) {
                                    VideoPlayerScreen(
                                        initialVideo = target,
                                        playlist = videoList.ifEmpty { listOf(target) },
                                        autoResumePosition = settings.autoResumePlayback,
                                        defaultSpeed = settings.defaultPlaybackSpeed,
                                        defaultRepeatMode = settings.defaultRepeatMode,
                                        defaultAutoPlayNext = settings.autoPlayNext,
                                        defaultSeekStepSec = settings.defaultSeekStepSec,
                                        visualizerStyle = settings.visualizerStyle,
                                        onBack = { navController.popBackStack() }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { navController.popBackStack() }
                                }
                            }

                            composable<SaveBoxRoute.PhotoViewer> { entry ->
                                val route = entry.toRoute<SaveBoxRoute.PhotoViewer>()
                                val photoList = completedDownloads.filter { it.mediaType == MediaType.IMAGE.name }
                                val target = photoList.firstOrNull { it.id == route.downloadId }
                                    ?: completedDownloads.firstOrNull { it.id == route.downloadId }

                                if (target != null) {
                                    PhotoViewerScreen(
                                        initialPhoto = target,
                                        photos = photoList.ifEmpty { listOf(target) },
                                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                                        onDelete = { viewModel.deleteDownload(it) },
                                        onBack = { navController.popBackStack() }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { navController.popBackStack() }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRewardedAdDialog) {
            RewardedDownloadPassDialog(
                onDismiss = { viewModel.dismissRewardedAdDialog() },
                onRewardGranted = { viewModel.grantDownloadPass() }
            )
        }

        activePopOffer?.let { offer ->
            val dismissStamp = maxOf(offer.effectiveTimestampMs(), System.currentTimeMillis())
            CustomPopOfferDialog(
                offer = offer,
                onDismiss = {
                    activePopOffer = null
                    viewModel.setLastDismissedPopAdMs(dismissStamp)
                },
                onActionClick = { ad ->
                    activePopOffer = null
                    viewModel.setLastDismissedPopAdMs(dismissStamp)
                    if (ad.actionUrl.startsWith("https://", ignoreCase = true)) {
                        openInAppBrowser(ad.actionUrl)
                    } else if (ad.promoCode.isNotBlank()) {
                        viewModel.showMessage("Promo code ready: ${ad.promoCode}")
                    }
                },
                onCopyPromo = { code ->
                    viewModel.showMessage("Copied promo code: $code")
                }
            )
        }
    }
}
