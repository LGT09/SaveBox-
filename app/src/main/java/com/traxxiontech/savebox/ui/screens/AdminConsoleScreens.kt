package com.traxxiontech.savebox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.MutableState
import androidx.compose.ui.text.style.TextAlign
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.traxxiontech.savebox.R
import com.traxxiontech.savebox.data.remote.AdminAnnouncement
import com.traxxiontech.savebox.data.remote.AdminTelemetryRepository
import com.traxxiontech.savebox.data.remote.AnnouncementCategory
import com.traxxiontech.savebox.data.remote.AnnouncementsRepository
import com.traxxiontech.savebox.data.remote.PopOfferAccent
import com.traxxiontech.savebox.data.remote.PopOfferAd
import com.traxxiontech.savebox.data.remote.UpdatesNotificationHelper
import com.traxxiontech.savebox.i18n.LocalAppStrings
import com.traxxiontech.savebox.ui.components.CustomPopOfferDialog
import com.traxxiontech.savebox.ui.components.LiquidGlassCard
import com.traxxiontech.savebox.ui.components.MediaSourceBadgeChip
import com.traxxiontech.savebox.ui.viewmodel.AdminSuiteViewModel
import com.traxxiontech.savebox.ui.viewmodel.AnalyticsUiState
import com.traxxiontech.savebox.ui.viewmodel.AnnouncementsUiState
import com.traxxiontech.savebox.ui.viewmodel.AnnouncementsViewModel
import com.traxxiontech.savebox.ui.viewmodel.PopAdsUiState
import java.text.DateFormat
import java.util.Date

@Composable
private fun rememberFirebaseUserState(): MutableState<FirebaseUser?> {
    val context = LocalContext.current
    val firebaseConfigured = remember(context) { ensureFirebaseInitialized(context) }
    val userState = remember(firebaseConfigured) {
        mutableStateOf(if (firebaseConfigured) Firebase.auth.currentUser else null)
    }
    DisposableEffect(firebaseConfigured) {
        if (!firebaseConfigured) return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { auth -> userState.value = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }
    return userState
}

@Composable
private fun rememberAdminSuiteViewModel(user: FirebaseUser): AdminSuiteViewModel = viewModel(
    key = "admin_suite_${user.uid}",
    factory = viewModelFactory {
        initializer {
            val app = checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
            }
            val dbId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            AdminSuiteViewModel(
                announcementsRepo = AnnouncementsRepository(db),
                telemetryRepo = AdminTelemetryRepository(db),
                currentUserId = user.uid,
                userEmail = user.email,
                emailVerified = user.isEmailVerified
            )
        }
    }
)

@Composable
private fun rememberBroadcastViewModel(user: FirebaseUser): AnnouncementsViewModel = viewModel(
    key = "admin_broadcast_${user.uid}",
    factory = viewModelFactory {
        initializer {
            val app = checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
            }
            val dbId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            AnnouncementsViewModel(
                repository = AnnouncementsRepository(db),
                currentUserId = user.uid,
                userEmail = user.email,
                emailVerified = user.isEmailVerified
            )
        }
    }
)

@Composable
private fun AdminTopHeader(
    title: String,
    icon: ImageVector,
    backTestTag: String,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag(backTestTag)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
        }
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AdminRestrictedGateCard(
    user: FirebaseUser?,
    onAuthSuccess: () -> Unit,
    onSignedOut: () -> Unit,
    onNotifyUserMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var signingIn by remember { mutableStateOf(false) }
    var inlineStatus by remember { mutableStateOf<String?>(null) }

    LiquidGlassCard(cornerRadius = 24.dp, contentPadding = 22.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Traxxion Admin Console",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (user == null) {
                    "Sign in with verified ${AnnouncementsRepository.BOOTSTRAP_ADMIN_EMAIL} to view analytics, send updates, and manage pop-up offer ads."
                } else {
                    "Signed in as ${user.email ?: "Unknown"}. Admin tools are strictly locked to verified ${AnnouncementsRepository.BOOTSTRAP_ADMIN_EMAIL}."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            inlineStatus?.let { msg ->
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            if (user == null) {
                Button(
                    onClick = {
                        signingIn = true
                        inlineStatus = null
                        launchInteractiveGoogleSignIn(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onSuccess = {
                                signingIn = false
                                inlineStatus = null
                                onAuthSuccess()
                            },
                            onError = { err ->
                                signingIn = false
                                inlineStatus = err
                                onNotifyUserMessage(err)
                            },
                            onCancelled = { msg ->
                                signingIn = false
                                inlineStatus = msg
                            }
                        )
                    },
                    enabled = !signingIn,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (signingIn) "Signing in..." else "Sign in with Google")
                }
            } else {
                OutlinedButton(
                    onClick = {
                        signOutGoogleAccount(credentialManager, scope) {
                            onSignedOut()
                            onNotifyUserMessage("Signed out. You can now sign in with another Google account.")
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out & Switch Account")
                }
            }
        }
    }
}

@Composable
fun AdminConsoleHubScreen(
    onBack: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenBroadcasts: () -> Unit,
    onOpenPopAds: () -> Unit,
    onNotifyUserMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val userState = rememberFirebaseUserState()
    val currentUser = userState.value
    val isBootstrappedAdmin = currentUser != null &&
        AnnouncementsRepository.isBootstrappedAdminUser(currentUser.email, currentUser.isEmailVerified)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AdminTopHeader(
                    title = "Admin Console",
                    icon = Icons.Filled.AdminPanelSettings,
                    backTestTag = "admin_hub_back_button",
                    onBack = onBack
                )
            }

            if (currentUser == null || !isBootstrappedAdmin) {
                item {
                    AdminRestrictedGateCard(
                        user = currentUser,
                        onAuthSuccess = {
                            if (ensureFirebaseInitialized(context)) {
                                userState.value = Firebase.auth.currentUser
                            }
                        },
                        onSignedOut = { userState.value = null },
                        onNotifyUserMessage = onNotifyUserMessage
                    )
                }
            } else {
                item {
                    LiquidGlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Verified Administrator",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = currentUser.email.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            MediaSourceBadgeChip(label = "Admin Active")
                        }
                    }
                }

                item {
                    AdminDirectoryCard(
                        title = "App Analysis & User Telemetry",
                        subtitle = "Total users, total downloads, total & average time in app, active 24h",
                        icon = Icons.Filled.Analytics,
                        testTag = "admin_open_analytics_button",
                        onClick = onOpenAnalytics
                    )
                }

                item {
                    AdminDirectoryCard(
                        title = "Send Notifications & Updates",
                        subtitle = "Broadcast app messages, changelogs, and new version releases",
                        icon = Icons.Filled.NotificationsActive,
                        testTag = "admin_open_broadcasts_button",
                        onClick = onOpenBroadcasts
                    )
                }

                item {
                    AdminDirectoryCard(
                        title = "Custom Pop-Up Offer Ads",
                        subtitle = "Design and publish special offer pop-up cards to users' screens",
                        icon = Icons.Filled.LocalOffer,
                        testTag = "admin_open_pop_ads_button",
                        onClick = onOpenPopAds
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminDirectoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        cornerRadius = 22.dp,
        contentPadding = 18.dp,
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun AdminAnalyticsScreen(
    onBack: () -> Unit,
    onNotifyUserMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val userState = rememberFirebaseUserState()
    val currentUser = userState.value
    val isAllowed = currentUser != null &&
        AnnouncementsRepository.isBootstrappedAdminUser(currentUser.email, currentUser.isEmailVerified)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            AdminTopHeader(
                title = "App Analysis",
                icon = Icons.Filled.Analytics,
                backTestTag = "admin_analytics_back_button",
                onBack = onBack
            )

            if (currentUser == null || !isAllowed) {
                AdminRestrictedGateCard(
                    user = currentUser,
                    onAuthSuccess = {
                        if (ensureFirebaseInitialized(context)) {
                            userState.value = Firebase.auth.currentUser
                        }
                    },
                    onSignedOut = { userState.value = null },
                    onNotifyUserMessage = onNotifyUserMessage
                )
            } else {
                key(currentUser.uid) {
                    val adminVm = rememberAdminSuiteViewModel(currentUser)
                    val state by adminVm.analyticsState.collectAsStateWithLifecycle()

                    when (val ui = state) {
                        is AnalyticsUiState.Loading -> {
                            LiquidGlassCard(cornerRadius = 20.dp, contentPadding = 24.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("Loading SaveBox app telemetry...")
                                }
                            }
                        }

                        is AnalyticsUiState.Error -> {
                            LiquidGlassCard(cornerRadius = 20.dp, contentPadding = 18.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = ui.message,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    OutlinedButton(onClick = { adminVm.refresh() }, shape = RoundedCornerShape(12.dp)) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                }
                            }
                        }

                        is AnalyticsUiState.Success -> {
                            val summary = ui.summary
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AnalyticsMetricCard(
                                            label = "Total Users",
                                            value = "${summary.totalUsers}",
                                            icon = Icons.Filled.Group,
                                            modifier = Modifier.weight(1f)
                                        )
                                        AnalyticsMetricCard(
                                            label = "Total Downloads",
                                            value = "${summary.totalDownloads}",
                                            icon = Icons.Filled.Download,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AnalyticsMetricCard(
                                            label = "Time in App",
                                            value = AdminTelemetryRepository.formatDurationHuman(summary.totalTimeInAppMs),
                                            icon = Icons.Filled.Schedule,
                                            modifier = Modifier.weight(1f)
                                        )
                                        AnalyticsMetricCard(
                                            label = "Avg / User",
                                            value = AdminTelemetryRepository.formatDurationHuman(summary.avgTimePerUserMs),
                                            icon = Icons.Filled.Analytics,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AnalyticsMetricCard(
                                            label = "Total Sessions",
                                            value = "${summary.totalSessions}",
                                            icon = Icons.Filled.NotificationsActive,
                                            modifier = Modifier.weight(1f)
                                        )
                                        AnalyticsMetricCard(
                                            label = "Active (24h)",
                                            value = "${summary.activeLast24hUsers}",
                                            icon = Icons.Filled.Group,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                item {
                                    Text(
                                        text = "User Activity (${summary.users.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (summary.users.isEmpty()) {
                                    item {
                                        LiquidGlassCard(cornerRadius = 18.dp, contentPadding = 18.dp) {
                                            Text(
                                                text = "No user metrics recorded yet. Telemetry syncs automatically as signed-in users open SaveBox and download media.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    items(summary.users, key = { it.uid.ifBlank { it.id } }) { metric ->
                                        val lastSeenText = remember(metric.lastActiveAt) {
                                            metric.lastActiveAt?.toDate()?.let {
                                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it.time))
                                            } ?: "Active"
                                        }
                                        LiquidGlassCard(cornerRadius = 18.dp, contentPadding = 14.dp) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = metric.displayLabel,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "v${metric.appVersion} • $lastSeenText",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                MediaSourceBadgeChip(
                                                    label = "${metric.downloadsCount} DL • ${AdminTelemetryRepository.formatDurationHuman(metric.totalTimeInAppMs)}"
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Sessions: ${metric.sessionsCount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        contentPadding = 16.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun AdminBroadcastScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onNotifyUserMessage: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val userState = rememberFirebaseUserState()
    val currentUser = userState.value
    val isAllowed = currentUser != null &&
        AnnouncementsRepository.isBootstrappedAdminUser(currentUser.email, currentUser.isEmailVerified)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            AdminTopHeader(
                title = strings.adminStudioTitle,
                icon = Icons.Filled.Campaign,
                backTestTag = "admin_broadcast_back_button",
                onBack = onBack
            )

            if (currentUser == null || !isAllowed) {
                AdminRestrictedGateCard(
                    user = currentUser,
                    onAuthSuccess = {
                        if (ensureFirebaseInitialized(context)) {
                            userState.value = Firebase.auth.currentUser
                        }
                    },
                    onSignedOut = { userState.value = null },
                    onNotifyUserMessage = onNotifyUserMessage
                )
            } else {
                key(currentUser.uid) {
                    val vm = rememberBroadcastViewModel(currentUser)
                    val adminFeedState by vm.adminFeedState.collectAsStateWithLifecycle()
                    val isSubmitting by vm.isSubmitting.collectAsStateWithLifecycle()
                    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()

                    LaunchedEffect(statusBanner) {
                        statusBanner?.let {
                            onNotifyUserMessage(it)
                            vm.consumeStatusBanner()
                        }
                    }

                    var category by remember { mutableStateOf(AnnouncementCategory.MESSAGE) }
                    var title by remember { mutableStateOf("") }
                    var message by remember { mutableStateOf("") }
                    var versionName by remember { mutableStateOf("") }
                    var versionCodeText by remember { mutableStateOf("") }
                    var changelog by remember { mutableStateOf("") }
                    var updateUrl by remember { mutableStateOf("https://traxxiontech.com") }
                    var publishNow by remember { mutableStateOf(true) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            LiquidGlassCard(cornerRadius = 24.dp, contentPadding = 16.dp) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AnnouncementCategory.entries.forEach { cat ->
                                        FilterChip(
                                            selected = category == cat,
                                            onClick = { category = cat },
                                            label = { Text(cat.label) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    label = { Text("Headline / Title") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_post_title_input")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = message,
                                    onValueChange = { message = it },
                                    label = { Text("Message to SaveBox users") },
                                    minLines = 3,
                                    maxLines = 6,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_post_message_input")
                                )

                                if (category != AnnouncementCategory.MESSAGE) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = versionName,
                                            onValueChange = { versionName = it },
                                            label = { Text("Version (e.g. 2.1.0)") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = versionCodeText,
                                            onValueChange = { versionCodeText = it.filter { c -> c.isDigit() } },
                                            label = { Text("Build #") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.weight(0.7f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = changelog,
                                        onValueChange = { changelog = it },
                                        label = { Text("What's new / Changelog") },
                                        minLines = 2,
                                        maxLines = 5,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = updateUrl,
                                        onValueChange = { updateUrl = it },
                                        label = { Text("Update / Play Store URL") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Publish live & notify users", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = publishNow, onCheckedChange = { publishNow = it })
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        vm.publishBroadcast(
                                            category = category,
                                            title = title,
                                            message = message,
                                            published = publishNow,
                                            versionName = versionName,
                                            versionCodeText = versionCodeText,
                                            changelog = changelog,
                                            updateUrl = updateUrl,
                                            onPublishedSuccess = {
                                                if (publishNow) {
                                                    UpdatesNotificationHelper.notifyAnnouncement(
                                                        context = context,
                                                        announcement = AdminAnnouncement(
                                                            id = "local_${System.currentTimeMillis()}",
                                                            category = category.code,
                                                            title = title.trim(),
                                                            message = message.trim(),
                                                            versionName = versionName.trim()
                                                        )
                                                    )
                                                }
                                                title = ""
                                                message = ""
                                                changelog = ""
                                            }
                                        )
                                    },
                                    enabled = !isSubmitting,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("admin_publish_button")
                                ) {
                                    if (isSubmitting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.publishBroadcast, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        when (val feed = adminFeedState) {
                            is AnnouncementsUiState.Success -> {
                                items(feed.items, key = { it.id }) { item ->
                                    AnnouncementCard(
                                        announcement = item,
                                        showAdminControls = true,
                                        onTogglePublished = { vm.togglePublished(item) },
                                        onDelete = { vm.deleteAnnouncement(item) },
                                        onOpenUrl = onOpenUrl
                                    )
                                }
                            }
                            is AnnouncementsUiState.Error -> {
                                item {
                                    Text(feed.message, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            AnnouncementsUiState.Loading -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPopAdsScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onNotifyUserMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val userState = rememberFirebaseUserState()
    val currentUser = userState.value
    val isAllowed = currentUser != null &&
        AnnouncementsRepository.isBootstrappedAdminUser(currentUser.email, currentUser.isEmailVerified)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            AdminTopHeader(
                title = "Pop-Up Offer Ads",
                icon = Icons.Filled.LocalOffer,
                backTestTag = "admin_pop_ads_back_button",
                onBack = onBack
            )

            if (currentUser == null || !isAllowed) {
                AdminRestrictedGateCard(
                    user = currentUser,
                    onAuthSuccess = {
                        if (ensureFirebaseInitialized(context)) {
                            userState.value = Firebase.auth.currentUser
                        }
                    },
                    onSignedOut = { userState.value = null },
                    onNotifyUserMessage = onNotifyUserMessage
                )
            } else {
                key(currentUser.uid) {
                    val adminVm = rememberAdminSuiteViewModel(currentUser)
                    val popAdsState by adminVm.adminPopAdsState.collectAsStateWithLifecycle()
                    val isSubmitting by adminVm.isSubmitting.collectAsStateWithLifecycle()
                    val statusBanner by adminVm.statusBanner.collectAsStateWithLifecycle()

                    LaunchedEffect(statusBanner) {
                        statusBanner?.let {
                            onNotifyUserMessage(it)
                            adminVm.consumeStatusBanner()
                        }
                    }

                    var badgeText by remember { mutableStateOf("SPECIAL OFFER") }
                    var title by remember { mutableStateOf("") }
                    var body by remember { mutableStateOf("") }
                    var promoCode by remember { mutableStateOf("") }
                    var ctaLabel by remember { mutableStateOf("Claim Offer") }
                    var actionUrl by remember { mutableStateOf("https://traxxiontech.com") }
                    var accent by remember { mutableStateOf(PopOfferAccent.CYAN) }
                    var activeNow by remember { mutableStateOf(true) }
                    var previewOffer by remember { mutableStateOf<PopOfferAd?>(null) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            LiquidGlassCard(cornerRadius = 24.dp, contentPadding = 16.dp) {
                                Text(
                                    text = "Create Custom Pop-Up Special Offer",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = badgeText,
                                    onValueChange = { badgeText = it },
                                    label = { Text("Badge Label (e.g. FLASH OFFER)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    label = { Text("Offer Headline") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_pop_ad_title_input")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = body,
                                    onValueChange = { body = it },
                                    label = { Text("Offer Message / Description") },
                                    minLines = 3,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_pop_ad_body_input")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = promoCode,
                                        onValueChange = { promoCode = it },
                                        label = { Text("Promo Code (Optional)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = ctaLabel,
                                        onValueChange = { ctaLabel = it },
                                        label = { Text("Button Label") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = actionUrl,
                                    onValueChange = { actionUrl = it },
                                    label = { Text("Action URL (Optional https://...)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Accent Style", style = MaterialTheme.typography.labelLarge)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PopOfferAccent.entries.forEach { acc ->
                                        FilterChip(
                                            selected = accent == acc,
                                            onClick = { accent = acc },
                                            label = { Text(acc.label) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Show live to users on screen", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = activeNow, onCheckedChange = { activeNow = it })
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            previewOffer = PopOfferAd(
                                                id = "preview",
                                                badgeText = badgeText.ifBlank { "SPECIAL OFFER" },
                                                title = title.ifBlank { "SaveBox Special Offer" },
                                                body = body.ifBlank { "Preview of your custom special offer pop-up card." },
                                                promoCode = promoCode.trim(),
                                                ctaLabel = ctaLabel.ifBlank { "Claim Offer" },
                                                actionUrl = actionUrl.trim(),
                                                accentStyle = accent.code,
                                                active = true
                                            )
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(0.9f)
                                    ) {
                                        Icon(Icons.Filled.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Preview")
                                    }

                                    Button(
                                        onClick = {
                                            adminVm.createPopOfferAd(
                                                badgeText = badgeText,
                                                title = title,
                                                body = body,
                                                promoCode = promoCode,
                                                ctaLabel = ctaLabel,
                                                actionUrl = actionUrl,
                                                accent = accent,
                                                active = activeNow,
                                                onCreated = {
                                                    title = ""
                                                    body = ""
                                                    promoCode = ""
                                                }
                                            )
                                        },
                                        enabled = !isSubmitting,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .testTag("admin_publish_pop_ad_button")
                                    ) {
                                        if (isSubmitting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Publish Pop-Up", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        when (val ui = popAdsState) {
                            is PopAdsUiState.Loading -> {
                                item {
                                    Text("Loading pop-up offers...", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            is PopAdsUiState.Error -> {
                                item {
                                    Text(ui.message, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            is PopAdsUiState.Success -> {
                                item {
                                    Text(
                                        text = "Configured Pop-Up Offers (${ui.items.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                items(ui.items, key = { it.id }) { offer ->
                                    LiquidGlassCard(cornerRadius = 20.dp, contentPadding = 14.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                MediaSourceBadgeChip(label = offer.badgeText)
                                                if (!offer.active) {
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                                                    ) {
                                                        Text(
                                                            text = "Paused",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Row {
                                                IconButton(onClick = { adminVm.togglePopAdActive(offer) }) {
                                                    Icon(
                                                        imageVector = if (offer.active) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                                        contentDescription = "Toggle Active"
                                                    )
                                                }
                                                IconButton(onClick = { adminVm.deletePopAd(offer) }) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Delete,
                                                        contentDescription = "Delete Offer",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(offer.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(offer.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (offer.promoCode.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Promo: ${offer.promoCode} • CTA: ${offer.ctaLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    previewOffer?.let { sample ->
                        CustomPopOfferDialog(
                            offer = sample,
                            onDismiss = { previewOffer = null },
                            onActionClick = { ad ->
                                previewOffer = null
                                if (ad.actionUrl.startsWith("https://", ignoreCase = true)) {
                                    onOpenUrl(ad.actionUrl)
                                }
                            },
                            onCopyPromo = { code ->
                                onNotifyUserMessage("Copied promo code: $code")
                            }
                        )
                    }
                }
            }
        }
    }
}
