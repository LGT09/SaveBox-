package com.traxxiontech.savebox.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.traxxiontech.savebox.BuildConfig
import com.traxxiontech.savebox.data.remote.PopOfferAccent
import com.traxxiontech.savebox.data.remote.PopOfferAd
import com.traxxiontech.savebox.ui.theme.AuroraViolet
import com.traxxiontech.savebox.ui.theme.ElectricCyan
import com.traxxiontech.savebox.ui.theme.EmeraldMint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SaveBoxAdUnits {
    const val APP_ID = "ca-app-pub-4601877857713565~1719613958"
    const val NATIVE_ADVANCED_ID = "ca-app-pub-4601877857713565/6695453519"
    const val BANNER_ID = "ca-app-pub-4601877857713565/6252600380"
    const val APP_OPEN_ID = "ca-app-pub-4601877857713565/8831817213"
    const val APP_ADS_TXT_LINE = "google.com, pub-4601877857713565, DIRECT, f08c47fec0942fa0"

    // Google AdMob official test ad unit IDs for reliable fill in debug/emulator builds
    const val TEST_BANNER_ID = "ca-app-pub-3940256099942544/6300978111"
    const val TEST_NATIVE_ID = "ca-app-pub-3940256099942544/2247696110"
    const val TEST_APP_OPEN_ID = "ca-app-pub-3940256099942544/9257395921"
    const val TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"

    fun resolvedBannerId(): String = if (BuildConfig.DEBUG) TEST_BANNER_ID else BANNER_ID
    fun resolvedNativeId(): String = if (BuildConfig.DEBUG) TEST_NATIVE_ID else NATIVE_ADVANCED_ID
    fun resolvedAppOpenId(): String = if (BuildConfig.DEBUG) TEST_APP_OPEN_ID else APP_OPEN_ID
    fun resolvedRewardedId(): String {
        if (BuildConfig.DEBUG) return TEST_REWARDED_ID
        return BuildConfig.ADMOB_REWARDED_AD_UNIT_ID.takeIf { it.isNotBlank() } ?: TEST_REWARDED_ID
    }
}

object SaveBoxAdsManager {
    private const val TAG = "SaveBoxAds"
    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    @Volatile
    private var initStarted = false

    fun initialize(context: Context) {
        if (_isInitialized.value || initStarted) return
        initStarted = true
        val appCtx = context.applicationContext
        runCatching {
            val config = RequestConfiguration.Builder().build()
            MobileAds.setRequestConfiguration(config)
            MobileAds.initialize(appCtx) { status ->
                Log.d(TAG, "MobileAds initialized: ${status.adapterStatusMap.keys}")
                _isInitialized.value = true
                AppOpenAdManager.loadAd(appCtx)
                RewardedAdManager.preloadAd(appCtx)
            }
        }.onFailure { err ->
            Log.w(TAG, "MobileAds initialization fallback: ${err.message}")
            _isInitialized.value = true
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object AppOpenAdManager {
    private const val TAG = "SaveBoxAds"
    private var appOpenAd: AppOpenAd? = null
    private var isLoading = false
    private var isShowing = false
    private var lastLoadedAtMs = 0L
    private var lastShownAtMs = 0L

    @Volatile
    var isOtherFullScreenAdActive = false

    fun loadAd(context: Context) {
        if (isLoading || isAdAvailable()) return
        isLoading = true
        val appCtx = context.applicationContext
        runCatching {
            val request = AdRequest.Builder().build()
            AppOpenAd.load(
                appCtx,
                SaveBoxAdUnits.resolvedAppOpenId(),
                request,
                object : AppOpenAd.AppOpenAdLoadCallback() {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        appOpenAd = ad
                        isLoading = false
                        lastLoadedAtMs = System.currentTimeMillis()
                        Log.d(TAG, "AppOpenAd loaded")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoading = false
                        Log.w(TAG, "AppOpenAd failed (${error.code}): ${error.message}")
                    }
                }
            )
        }.onFailure {
            isLoading = false
        }
    }

    private fun isAdAvailable(): Boolean {
        appOpenAd ?: return false
        val ageMs = System.currentTimeMillis() - lastLoadedAtMs
        return ageMs < 4 * 60 * 60_000L
    }

    fun showAdIfAvailable(activity: Activity) {
        if (isShowing || isOtherFullScreenAdActive) return
        val now = System.currentTimeMillis()
        if (now - lastShownAtMs < 3 * 60_000L) return

        val ad = appOpenAd
        if (ad == null || !isAdAvailable()) {
            loadAd(activity)
            return
        }

        isShowing = true
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                appOpenAd = null
                isShowing = false
                lastShownAtMs = System.currentTimeMillis()
                loadAd(activity)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                appOpenAd = null
                isShowing = false
                loadAd(activity)
            }

            override fun onAdShowedFullScreenContent() {
                lastShownAtMs = System.currentTimeMillis()
            }
        }
        runCatching { ad.show(activity) }.onFailure {
            isShowing = false
            appOpenAd = null
        }
    }
}

object RewardedAdManager {
    private const val TAG = "SaveBoxAds"
    private var cachedRewardedAd: RewardedAd? = null
    private var isLoading = false

    fun hasReadyAd(): Boolean = cachedRewardedAd != null

    fun preloadAd(context: Context) {
        if (cachedRewardedAd != null || isLoading) return
        loadAd(context, onLoaded = {}, onFailed = {})
    }

    fun loadAd(
        context: Context,
        onLoaded: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        if (cachedRewardedAd != null) {
            onLoaded()
            return
        }
        if (isLoading) return
        isLoading = true
        SaveBoxAdsManager.initialize(context)
        val appCtx = context.applicationContext
        val unitId = SaveBoxAdUnits.resolvedRewardedId()

        runCatching {
            RewardedAd.load(
                appCtx,
                unitId,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        cachedRewardedAd = ad
                        isLoading = false
                        Log.d(TAG, "RewardedAd loaded ($unitId)")
                        onLoaded()
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        cachedRewardedAd = null
                        isLoading = false
                        Log.w(TAG, "RewardedAd failed (${error.code}): ${error.message}")
                        onFailed("Ad unavailable (${error.message}). Check connection and tap Retry.")
                    }
                }
            )
        }.onFailure { err ->
            cachedRewardedAd = null
            isLoading = false
            onFailed(err.localizedMessage ?: "Unable to load video ad")
        }
    }

    fun showAd(
        activity: Activity,
        onRewardConfirmed: () -> Unit,
        onClosedBeforeEnd: () -> Unit,
        onFailedToShow: (String) -> Unit
    ) {
        val ad = cachedRewardedAd
        if (ad == null) {
            onFailedToShow("Video ad is still loading. Please wait a moment.")
            return
        }
        cachedRewardedAd = null
        var earnedReward = false
        AppOpenAdManager.isOtherFullScreenAdActive = true

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                AppOpenAdManager.isOtherFullScreenAdActive = false
                preloadAd(activity)
                if (earnedReward) {
                    onRewardConfirmed()
                } else {
                    onClosedBeforeEnd()
                }
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                AppOpenAdManager.isOtherFullScreenAdActive = false
                preloadAd(activity)
                onFailedToShow("Could not display video ad: ${error.message}")
            }

            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "RewardedAd showing full screen")
            }
        }

        runCatching {
            ad.show(activity) { rewardItem ->
                Log.d(TAG, "RewardedAd confirmed video completion: ${rewardItem.amount} ${rewardItem.type}")
                earnedReward = true
            }
        }.onFailure { err ->
            AppOpenAdManager.isOtherFullScreenAdActive = false
            preloadAd(activity)
            onFailedToShow(err.localizedMessage ?: "Failed to launch video ad")
        }
    }
}

@Composable
fun AdBannerView(
    modifier: Modifier = Modifier,
    adUnitId: String = SaveBoxAdUnits.resolvedBannerId(),
    compact: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val adsInitialized by SaveBoxAdsManager.isInitialized.collectAsStateWithLifecycle()
    var retryAttempt by remember { mutableIntStateOf(0) }
    var adLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        SaveBoxAdsManager.initialize(context)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compact) 4.dp else 12.dp,
                vertical = if (compact) 2.dp else 6.dp
            )
    ) {
        val adWidthDp = maxWidth.value.toInt().coerceIn(300, 728)
        val adaptiveSize = remember(context, adWidthDp) {
            runCatching {
                AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp)
            }.getOrDefault(AdSize.BANNER)
        }
        val adView = remember(context, adUnitId, adaptiveSize) {
            AdView(context).apply {
                setAdSize(adaptiveSize)
                this.adUnitId = adUnitId
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        adLoaded = true
                        Log.d("SaveBoxAds", "Banner loaded ($adUnitId)")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        adLoaded = false
                        Log.w("SaveBoxAds", "Banner failed (${error.code}): ${error.message}")
                        if (retryAttempt < 2) {
                            retryAttempt++
                        }
                    }
                }
            }
        }

        LaunchedEffect(adsInitialized, retryAttempt, adView) {
            if (!adsInitialized) return@LaunchedEffect
            if (retryAttempt > 0) delay(3000L * retryAttempt)
            runCatching { adView.loadAd(AdRequest.Builder().build()) }
        }

        DisposableEffect(lifecycleOwner, adView) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
                    Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                runCatching { adView.destroy() }
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = if (compact) 14.dp else 18.dp,
            contentPadding = if (compact) 4.dp else 8.dp
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { adView },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((adaptiveSize.height.takeIf { it > 0 } ?: 50).dp)
                )
            }
        }
    }
}

/**
 * Customized Player Ad Dock shown cleanly during video or audio playback.
 */
@Composable
fun PlayerSponsoredAdSection(
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val adsInitialized by SaveBoxAdsManager.isInitialized.collectAsStateWithLifecycle()
    val bannerUnitId = remember { SaveBoxAdUnits.resolvedBannerId() }

    LaunchedEffect(Unit) {
        SaveBoxAdsManager.initialize(context)
    }

    val adView = remember(context, bannerUnitId) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = bannerUnitId
            adListener = object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w("SaveBoxAds", "Player banner failed (${error.code}): ${error.message}")
                }
            }
        }
    }

    LaunchedEffect(adsInitialized, adView) {
        if (adsInitialized) {
            runCatching { adView.loadAd(AdRequest.Builder().build()) }
        }
    }

    DisposableEffect(lifecycleOwner, adView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { adView.destroy() }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_sponsored_ad_section"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sponsored Playback Partner",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Hide ad strip",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            AndroidView(
                factory = { adView },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            )
        }
    }
}

/**
 * Loads an AdMob Native Advanced Ad styled to blend into SaveBox's glass aesthetic.
 */
@Composable
fun NativeAdvancedAdSlot(
    modifier: Modifier = Modifier,
    adUnitId: String = SaveBoxAdUnits.resolvedNativeId()
) {
    val context = LocalContext.current
    val adsInitialized by SaveBoxAdsManager.isInitialized.collectAsStateWithLifecycle()
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }
    var loadFailed by remember { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary.toArgb()
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary.toArgb()
    val textPrimaryColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val textSecondaryColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()

    LaunchedEffect(Unit) {
        SaveBoxAdsManager.initialize(context)
    }

    DisposableEffect(adUnitId, adsInitialized) {
        var activeAd: NativeAd? = null
        if (adsInitialized) {
            runCatching {
                val loader = AdLoader.Builder(context, adUnitId)
                    .forNativeAd { ad ->
                        activeAd?.destroy()
                        activeAd = ad
                        nativeAd = ad
                        loadFailed = false
                    }
                    .withAdListener(object : AdListener() {
                        override fun onAdFailedToLoad(error: LoadAdError) {
                            Log.w("SaveBoxAds", "Native ad failed (${error.code}): ${error.message}")
                            loadFailed = true
                        }
                    })
                    .withNativeAdOptions(NativeAdOptions.Builder().build())
                    .build()
                loader.loadAd(AdRequest.Builder().build())
            }.onFailure {
                loadFailed = true
            }
        }
        onDispose {
            activeAd?.destroy()
            nativeAd = null
        }
    }

    val loaded = nativeAd
    if (loaded != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            AndroidView(
                factory = { ctx ->
                    NativeAdView(ctx).apply {
                        val container = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(24, 20, 24, 20)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            )
                        }
                        val headerRow = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        val iconView = ImageView(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(96, 96).apply {
                                marginEnd = 20
                            }
                            scaleType = ImageView.ScaleType.CENTER_CROP
                        }
                        val titleCol = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(
                                0,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                1f
                            )
                        }
                        val badge = TextView(ctx).apply {
                            text = "AD • SPONSORED"
                            textSize = 10f
                            setTextColor(textSecondaryColor)
                        }
                        val headline = TextView(ctx).apply {
                            textSize = 15f
                            setTextColor(textPrimaryColor)
                            setPadding(0, 4, 0, 2)
                        }
                        titleCol.addView(badge)
                        titleCol.addView(headline)
                        headerRow.addView(iconView)
                        headerRow.addView(titleCol)

                        val mediaView = MediaView(ctx).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                320
                            ).apply {
                                topMargin = 14
                                bottomMargin = 10
                            }
                        }
                        val body = TextView(ctx).apply {
                            textSize = 12f
                            setTextColor(textSecondaryColor)
                            setPadding(0, 0, 0, 12)
                        }
                        val cta = Button(ctx).apply {
                            gravity = Gravity.CENTER
                            setBackgroundColor(primaryColor)
                            setTextColor(onPrimaryColor)
                        }
                        container.addView(headerRow)
                        container.addView(mediaView)
                        container.addView(body)
                        container.addView(cta)
                        addView(container)

                        this.iconView = iconView
                        this.headlineView = headline
                        this.mediaView = mediaView
                        this.bodyView = body
                        this.callToActionView = cta
                    }
                },
                update = { adView ->
                    (adView.headlineView as? TextView)?.text = loaded.headline ?: "Sponsored Partner"
                    (adView.bodyView as? TextView)?.text = loaded.body ?: "Supports free SaveBox media downloads."
                    val iconImg = adView.iconView as? ImageView
                    val iconDrawable = loaded.icon?.drawable
                    if (iconDrawable != null) {
                        iconImg?.setImageDrawable(iconDrawable)
                        iconImg?.visibility = android.view.View.VISIBLE
                    } else {
                        iconImg?.visibility = android.view.View.GONE
                    }
                    adView.mediaView?.setMediaContent(loaded.mediaContent)
                    val ctaBtn = adView.callToActionView as? Button
                    if (loaded.callToAction != null) {
                        ctaBtn?.text = loaded.callToAction
                        ctaBtn?.visibility = android.view.View.VISIBLE
                    } else {
                        ctaBtn?.visibility = android.view.View.GONE
                    }
                    adView.setNativeAd(loaded)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else if (loadFailed) {
        AdBannerView(modifier = modifier, compact = true)
    } else {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .height(100.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "Loading sponsored preview...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private const val REQUIRED_REWARDED_ADS_FOR_PASS = 3

@Composable
fun RewardedDownloadPassDialog(
    onDismiss: () -> Unit,
    onRewardGranted: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    var completedAds by remember { mutableIntStateOf(0) }
    var isLoadingAd by remember { mutableStateOf(true) }
    var isAdReady by remember { mutableStateOf(RewardedAdManager.hasReadyAd()) }
    var isShowingAd by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun loadNextVideoAd() {
        if (RewardedAdManager.hasReadyAd()) {
            isLoadingAd = false
            isAdReady = true
            statusMessage = null
            return
        }
        isLoadingAd = true
        isAdReady = false
        statusMessage = null
        RewardedAdManager.loadAd(
            context = context,
            onLoaded = {
                isLoadingAd = false
                isAdReady = true
                statusMessage = null
            },
            onFailed = { err ->
                isLoadingAd = false
                isAdReady = false
                statusMessage = err
            }
        )
    }

    LaunchedEffect(Unit) {
        loadNextVideoAd()
    }

    Dialog(
        onDismissRequest = { if (!isShowingAd) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isShowingAd,
            dismissOnClickOutside = !isShowingAd
        )
    ) {
        GlassCard(
            cornerRadius = 26.dp,
            contentPadding = 22.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rewarded_download_pass_dialog")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Unlock 10-Min Download Pass",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Watch 3 full-screen video ads all the way to the end. Time is granted once all 3 ads confirm completion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 3-Ad Completion Stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    repeat(REQUIRED_REWARDED_ADS_FOR_PASS) { idx ->
                        val isDone = idx < completedAds
                        val isCurrent = idx == completedAds
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isDone -> EmeraldMint.copy(alpha = 0.22f)
                                isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isDone -> EmeraldMint
                                    isCurrent -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isDone) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Ad ${idx + 1} completed",
                                        tint = EmeraldMint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isCurrent) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Ad ${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isDone || isCurrent) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { completedAds.toFloat() / REQUIRED_REWARDED_ADS_FOR_PASS.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$completedAds / $REQUIRED_REWARDED_ADS_FOR_PASS full-screen video ads verified",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                statusMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                when {
                    isLoadingAd -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Loading Video Ad (${completedAds + 1}/$REQUIRED_REWARDED_ADS_FOR_PASS)...")
                        }
                    }
                    isAdReady -> {
                        Button(
                            onClick = {
                                if (activity == null) {
                                    statusMessage = "Unable to show full-screen ad from this screen."
                                    return@Button
                                }
                                isShowingAd = true
                                statusMessage = null
                                RewardedAdManager.showAd(
                                    activity = activity,
                                    onRewardConfirmed = {
                                        isShowingAd = false
                                        val nextCount = completedAds + 1
                                        completedAds = nextCount
                                        if (nextCount >= REQUIRED_REWARDED_ADS_FOR_PASS) {
                                            onRewardGranted()
                                        } else {
                                            loadNextVideoAd()
                                        }
                                    },
                                    onClosedBeforeEnd = {
                                        isShowingAd = false
                                        statusMessage =
                                            "Video closed before the end — watch the full ad to count ($completedAds/$REQUIRED_REWARDED_ADS_FOR_PASS)."
                                        loadNextVideoAd()
                                    },
                                    onFailedToShow = { err ->
                                        isShowingAd = false
                                        statusMessage = err
                                        loadNextVideoAd()
                                    }
                                )
                            },
                            enabled = !isShowingAd,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("watch_rewarded_ad_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Watch Video Ad (${completedAds + 1}/$REQUIRED_REWARDED_ADS_FOR_PASS)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    else -> {
                        Button(
                            onClick = { loadNextVideoAd() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("retry_rewarded_ad_button"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Retry Loading Video Ad", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = onDismiss,
                    enabled = !isShowingAd
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
fun CustomPopOfferDialog(
    offer: PopOfferAd,
    onDismiss: () -> Unit,
    onActionClick: (PopOfferAd) -> Unit,
    onCopyPromo: (String) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val accentColor = when (offer.accentEnum()) {
        PopOfferAccent.CYAN -> ElectricCyan
        PopOfferAccent.EMERALD -> EmeraldMint
        PopOfferAccent.AMBER -> Color(0xFFD97706)
        PopOfferAccent.ROSE -> AuroraViolet
    }

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(
            cornerRadius = 26.dp,
            contentPadding = 22.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_pop_offer_dialog")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalOffer,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = offer.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pop_offer_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Offer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = offer.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (offer.promoCode.isNotBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(offer.promoCode))
                            onCopyPromo(offer.promoCode)
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy Promo Code",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Code: ${offer.promoCode}",
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { onActionClick(offer) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pop_offer_cta_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(offer.ctaLabel, fontWeight = FontWeight.Bold)
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("pop_offer_dismiss_button")
                ) {
                    Text("Maybe Later")
                }
            }
        }
    }
}
