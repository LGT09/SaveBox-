package com.traxxiontech.savebox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.traxxiontech.savebox.data.download.DocumentFileManager
import com.traxxiontech.savebox.data.download.StorageManager
import com.traxxiontech.savebox.data.local.DownloadEntity
import com.traxxiontech.savebox.data.local.FavoriteEntity
import com.traxxiontech.savebox.data.local.SaveBoxDatabase
import com.traxxiontech.savebox.data.local.SettingsDataStore
import com.traxxiontech.savebox.data.local.UserSettings
import com.traxxiontech.savebox.data.remote.AdminAnnouncement
import com.traxxiontech.savebox.data.remote.AdminTelemetryRepository
import com.traxxiontech.savebox.data.remote.AnnouncementCategory
import com.traxxiontech.savebox.data.remote.AnnouncementsRepository
import com.traxxiontech.savebox.data.remote.PopOfferAccent
import com.traxxiontech.savebox.data.remote.PopOfferAd
import com.traxxiontech.savebox.data.status.LocalMediaScanner
import com.traxxiontech.savebox.player.LrcParser
import com.traxxiontech.savebox.i18n.AppLanguage
import com.traxxiontech.savebox.i18n.stringsForLanguage
import com.traxxiontech.savebox.model.AppThemeMode
import com.traxxiontech.savebox.model.BackgroundColorBlendMode
import com.traxxiontech.savebox.model.RepeatPlaybackMode
import com.traxxiontech.savebox.ui.components.CustomPopOfferDialog
import com.traxxiontech.savebox.ui.components.RewardedDownloadPassDialog
import com.traxxiontech.savebox.ui.components.SaveBoxAdUnits
import com.traxxiontech.savebox.ui.components.ThumbnailDownloadProgressOverlay
import com.traxxiontech.savebox.ui.theme.ExtractedImageTheme
import com.traxxiontech.savebox.ui.theme.ImageColorExtractor
import com.traxxiontech.savebox.ui.theme.SaveBoxTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SaveBoxFeaturesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: SaveBoxDatabase
    private lateinit var storageManager: StorageManager
    private lateinit var documentFileManager: DocumentFileManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SaveBoxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        storageManager = StorageManager(context)
        documentFileManager = DocumentFileManager(context, storageManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun favoritesDao_insertsQueriesAndDeletesBookmarks() = runBlocking {
        val dao = db.favoritesDao()
        val favorite = FavoriteEntity(
            downloadId = 42L,
            title = "Harare Sunset Aerial",
            filePath = "/storage/emulated/0/Download/SaveBox/Videos/sunset.mp4",
            mediaType = "VIDEO",
            sourceHost = "youtube.com",
            durationMs = 180_000L,
            fileSizeBytes = 24_500_000L
        )
        dao.upsert(favorite)

        val all = dao.observeAllFavorites().first()
        assertEquals(1, all.size)
        assertEquals("Harare Sunset Aerial", all.first().title)
        assertEquals(42L, all.first().downloadId)
        assertTrue(dao.isFavoriteFlow(42L).first())
        assertNotNull(dao.getByDownloadId(42L))

        dao.deleteByDownloadId(42L)
        assertTrue(dao.observeAllFavorites().first().isEmpty())
        assertFalse(dao.isFavoriteFlow(42L).first())
        assertNull(dao.getByDownloadId(42L))
    }

    @Test
    fun documentFileManager_listsRenamesMovesAndDeletesFiles() = runBlocking {
        storageManager.ensureAllFolders()
        val videoFile = File(File(storageManager.getSaveBoxRootDir(), "Videos"), "clip_test.mp4")
        videoFile.writeText("sample-video-bytes")

        val createdDir = documentFileManager.createFolder("Videos", "TravelClips", isSafTree = false)
        assertTrue(createdDir)

        val listed = documentFileManager.listSaveBoxCategoryFiles("Videos")
        val targetEntry = listed.firstOrNull { it.name == "clip_test.mp4" }
        assertNotNull(targetEntry)
        assertTrue(listed.any { it.isDirectory && it.name == "TravelClips" })

        val renameResult = documentFileManager.renameEntry(targetEntry!!, "renamed_clip")
        assertTrue(renameResult.success)
        assertEquals("renamed_clip.mp4", renameResult.newName)

        val afterRename = documentFileManager.listSaveBoxCategoryFiles("Videos")
            .firstOrNull { it.name == "renamed_clip.mp4" }
        assertNotNull(afterRename)

        val moveResult = documentFileManager.moveToSaveBoxCategory(afterRename!!, "Favorites")
        assertTrue(moveResult.success)
        assertEquals("Favorites", moveResult.newFolder)

        val favoritesList = documentFileManager.listSaveBoxCategoryFiles("Favorites")
        val movedEntry = favoritesList.firstOrNull { it.name == "renamed_clip.mp4" }
        assertNotNull(movedEntry)

        val deleted = documentFileManager.deleteEntry(movedEntry!!)
        assertTrue(deleted)
        assertTrue(
            documentFileManager.listSaveBoxCategoryFiles("Favorites")
                .none { it.name == "renamed_clip.mp4" }
        )
    }

    @Test
    fun appAdsTxtAsset_matchesExactAdMobPublisherLine() {
        val assetText = context.assets.open("app-ads.txt").bufferedReader().use { it.readText().trim() }
        assertEquals(
            "google.com, pub-4601877857713565, DIRECT, f08c47fec0942fa0",
            assetText
        )
        assertEquals(SaveBoxAdUnits.APP_ADS_TXT_LINE, assetText)
    }

    @Test
    fun thumbnailDownloadProgressOverlay_rendersPercentageIndicator() {
        composeRule.setContent {
            SaveBoxTheme {
                ThumbnailDownloadProgressOverlay(
                    progress = 0.64f,
                    status = "DOWNLOADING",
                    isIndeterminate = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("64%").assertIsDisplayed()
    }

    @Test
    fun thumbnailDownloadProgressOverlay_rendersPausedIndicator() {
        composeRule.setContent {
            SaveBoxTheme {
                ThumbnailDownloadProgressOverlay(
                    progress = 0.40f,
                    status = "PAUSED",
                    isIndeterminate = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("||").assertIsDisplayed()
    }

    @Test
    fun rewardedDownloadPassDialog_displaysTenMinutePassPrompt() {
        composeRule.setContent {
            SaveBoxTheme {
                RewardedDownloadPassDialog(
                    onDismiss = {},
                    onRewardGranted = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rewarded_download_pass_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Unlock 10-Min Download Pass").assertIsDisplayed()
        composeRule.onNodeWithText("0 / 3 full-screen video ads verified").assertIsDisplayed()
    }

    @Test
    fun imageColorExtractor_extractsOpaqueThemeFromBitmap() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(AndroidColor.rgb(220, 90, 45))
        val paint = android.graphics.Paint().apply { color = AndroidColor.rgb(35, 160, 145) }
        canvas.drawRect(0f, 32f, 64f, 64f, paint)

        val extracted = ImageColorExtractor.extractThemeFromBitmap(bmp)
        bmp.recycle()

        assertTrue((extracted.primaryArgb ushr 24) == 0xFFL)
        assertTrue((extracted.secondaryArgb ushr 24) == 0xFFL)
        assertTrue((extracted.surfaceArgb ushr 24) == 0xFFL)
        assertTrue((extracted.backgroundArgb ushr 24) == 0xFFL)
    }

    @Test
    fun settingsDataStore_persistsBackgroundGridColumnsAndRepeatMode() = runBlocking {
        val store = SettingsDataStore(context)
        val sampleTheme = ExtractedImageTheme(
            primaryArgb = 0xFF7A56B4L,
            secondaryArgb = 0xFF49819EL,
            surfaceArgb = 0xFF141824L,
            backgroundArgb = 0xFF0A0D14L
        )
        store.setCustomBackground("/data/user/0/com.traxxiontech.savebox/files/backgrounds/bg.jpg", sampleTheme)
        store.setBackgroundColorBlendMode(BackgroundColorBlendMode.MANUAL_PALETTE)
        store.setLibraryGridColumns(6)
        store.setDefaultRepeatMode(RepeatPlaybackMode.REPEAT_ONE)
        store.setDefaultSeekStepSec(15)

        val loaded = store.settingsFlow.first()
        assertEquals("/data/user/0/com.traxxiontech.savebox/files/backgrounds/bg.jpg", loaded.backgroundImagePath)
        assertEquals(BackgroundColorBlendMode.MANUAL_PALETTE, loaded.backgroundColorBlendMode)
        assertEquals(0xFF7A56B4L, loaded.extractedPrimaryArgb)
        assertEquals(6, loaded.libraryGridColumns)
        assertEquals(RepeatPlaybackMode.REPEAT_ONE, loaded.defaultRepeatMode)
        assertEquals(15, loaded.defaultSeekStepSec)

        store.setLibraryGridColumns(99)
        assertEquals(6, store.settingsFlow.first().libraryGridColumns)
        store.setLibraryGridColumns(1)
        assertEquals(3, store.settingsFlow.first().libraryGridColumns)

        store.clearCustomBackground()
        val cleared = store.settingsFlow.first()
        assertNull(cleared.backgroundImagePath)
        assertNull(cleared.extractedPrimaryArgb)
    }

    @Test
    fun defaultUserSettings_usesLightPearlAndRequiresFirstLaunchLanguageSelection() {
        val defaults = UserSettings()
        assertEquals(AppThemeMode.LIGHT, defaults.themeMode)
        assertFalse(defaults.hasSelectedLanguage)
        assertEquals(3, defaults.libraryGridColumns)
    }

    @Test
    fun appLanguages_allTwelveIncludeFlagsAndDistinctTranslations() {
        assertEquals(12, AppLanguage.entries.size)
        AppLanguage.entries.forEach { lang ->
            assertTrue("Missing flag for ${lang.name}", lang.flag.isNotBlank())
            assertTrue(lang.displayWithFlag.startsWith(lang.flag))
            val strings = stringsForLanguage(lang)
            assertTrue(strings.selectLanguageTitle.isNotBlank())
            assertTrue(strings.continueWithLanguage.isNotBlank())
            assertTrue(strings.navHome.isNotBlank())
            assertTrue(strings.updatesHubTitle.isNotBlank())
        }
        assertEquals("Inicio", stringsForLanguage(AppLanguage.SPANISH).navHome)
        assertEquals("Kumba", stringsForLanguage(AppLanguage.SHONA).navHome)
    }

    @Test
    fun adminAnnouncement_validatesBootstrapAdminAndCategories() {
        assertTrue(AnnouncementsRepository.isBootstrappedAdminUser("traxxiontech@gmail.com", true))
        assertTrue(AnnouncementsRepository.isBootstrappedAdminUser("TRAXXIONTECH@gmail.com", true))
        assertFalse(AnnouncementsRepository.isBootstrappedAdminUser("traxxiontech@gmail.com", false))
        assertFalse(AnnouncementsRepository.isBootstrappedAdminUser("other@example.com", true))

        val post = AdminAnnouncement(
            id = "ann-1",
            category = AnnouncementCategory.NEW_VERSION.code,
            title = "SaveBox 2.0",
            message = "Light Pearl UI & Updates Hub",
            published = true,
            versionName = "2.0.0"
        )
        assertEquals(AnnouncementCategory.NEW_VERSION, post.categoryEnum())
        assertEquals(0L, post.effectiveTimestampMs())
    }

    @Test
    fun repeatPlaybackMode_labelsMatchOnScreenControls() {
        assertEquals("No Repeat", RepeatPlaybackMode.OFF.label)
        assertEquals("Repeat ×1", RepeatPlaybackMode.REPEAT_ONE.label)
        assertEquals("Auto Repeat", RepeatPlaybackMode.REPEAT_ALL.label)
    }

    @Test
    fun customPopOfferDialog_displaysAdminOfferAndPromoCode() {
        val offer = PopOfferAd(
            id = "offer-1",
            badgeText = "FLASH SALE",
            title = "Weekend VIP Pass",
            body = "Get SaveBox Pro themes and priority links.",
            promoCode = "SAVE2026",
            ctaLabel = "Claim Offer",
            accentStyle = PopOfferAccent.EMERALD.code,
            active = true
        )
        composeRule.setContent {
            SaveBoxTheme {
                CustomPopOfferDialog(
                    offer = offer,
                    onDismiss = {},
                    onActionClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_pop_offer_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("FLASH SALE").assertIsDisplayed()
        composeRule.onNodeWithText("Weekend VIP Pass").assertIsDisplayed()
        composeRule.onNodeWithText("Code: SAVE2026").assertIsDisplayed()
        composeRule.onNodeWithText("Claim Offer").assertIsDisplayed()
    }

    @Test
    fun adminTelemetry_formatsDurationsAndTracksLocalMetrics() = runBlocking {
        assertEquals("0m", AdminTelemetryRepository.formatDurationHuman(0L))
        assertEquals("45s", AdminTelemetryRepository.formatDurationHuman(45_000L))
        assertEquals("10m 5s", AdminTelemetryRepository.formatDurationHuman(605_000L))
        assertEquals("2h 5m", AdminTelemetryRepository.formatDurationHuman(7_500_000L))

        val store = SettingsDataStore(context)
        store.incrementDownloadTelemetry()
        store.incrementSessionsCount()
        store.addTimeInAppMs(125_000L)
        store.setLastDismissedPopAdMs(987654321L)

        val settings = store.settingsFlow.first()
        assertTrue(settings.localDownloadsCount >= 1)
        assertTrue(settings.localSessionsCount >= 1)
        assertTrue(settings.localTimeInAppMs >= 125_000L)
        assertEquals(987654321L, settings.lastDismissedPopAdMs)
    }

    @Test
    fun lrcParser_parsesTimestampsMultiTagsOffsetAndSidecarFiles() {
        runBlocking {
            val rawLrc = """
                [ti:SaveBox Anthem]
                [ar:Traxxion Tech]
                [offset:500]
                [00:05.50]First verse line
                [00:10.00][00:40.00]SaveBox chorus repeat
            """.trimIndent()

            val parsed = LrcParser.parse(rawLrc, "anthem.lrc")
            assertNotNull(parsed)
            assertTrue(parsed!!.isSynced)
            assertEquals("SaveBox Anthem", parsed.title)
            assertEquals("Traxxion Tech", parsed.artist)
            assertEquals(3, parsed.lines.size)
            // 5500ms - 500ms offset = 5000ms
            assertEquals(5_000L, parsed.lines[0].timeMs)
            assertEquals("First verse line", parsed.lines[0].text)
            // 10000ms - 500ms = 9500ms
            assertEquals(9_500L, parsed.lines[1].timeMs)
            assertEquals("SaveBox chorus repeat", parsed.lines[1].text)
            // 40000ms - 500ms = 39500ms
            assertEquals(39_500L, parsed.lines[2].timeMs)

            assertEquals(0, LrcParser.findActiveLineIndex(parsed.lines, 5_100L))
            assertEquals(1, LrcParser.findActiveLineIndex(parsed.lines, 12_000L))
            assertEquals(2, LrcParser.findActiveLineIndex(parsed.lines, 42_000L))

            // Sidecar .lrc next to local audio file
            storageManager.ensureAllFolders()
            val musicDir = File(storageManager.getSaveBoxRootDir(), "Music")
            val audioFile = File(musicDir, "MidnightEcho.mp3").apply { writeText("mp3-bytes") }
            val sidecarLrc = File(musicDir, "MidnightEcho.lrc").apply { writeText(rawLrc) }

            val entity = DownloadEntity(
                id = 77L,
                title = "MidnightEcho",
                fileName = audioFile.name,
                sourceUrl = audioFile.absolutePath,
                downloadUrl = audioFile.absolutePath,
                sourceHost = "SaveBox Music",
                mediaType = "AUDIO",
                qualityLabel = "Audio",
                localFilePath = audioFile.absolutePath,
                status = "COMPLETED"
            )
            val resolved = LrcParser.resolveLyricsForTrack(context, entity)
            assertNotNull(resolved)
            assertEquals(3, resolved!!.lines.size)

            sidecarLrc.delete()
            audioFile.delete()
        }
    }

    @Test
    fun localMediaScanner_deduplicatesDoubledEntriesAndPreservesFavorites() {
        runBlocking {
            storageManager.ensureAllFolders()
            val musicDir = File(storageManager.getSaveBoxRootDir(), "Music")
            val songFile = File(musicDir, "UniqueTrack.mp3").apply { writeText("0123456789ABCDEF") }

            val downloadDao = db.downloadDao()
            val mediaItemDao = db.mediaItemDao()

            // Simulate doubled entries: local SaveBox copy + duplicate MediaStore URI copy with same normalized filename & size
            downloadDao.insert(
                DownloadEntity(
                    title = "UniqueTrack",
                    fileName = "UniqueTrack.mp3",
                    sourceUrl = "content://media/picker/1",
                    downloadUrl = "content://media/picker/1",
                    sourceHost = "Device Import",
                    mediaType = "AUDIO",
                    qualityLabel = "Imported Audio",
                    fileSizeBytes = songFile.length(),
                    downloadedBytes = songFile.length(),
                    localFilePath = songFile.absolutePath,
                    localUri = "file://${songFile.absolutePath}",
                    folderCategory = "Music",
                    status = "COMPLETED",
                    isFavorite = false,
                    createdAt = 1000L
                )
            )
            downloadDao.insert(
                DownloadEntity(
                    title = "UniqueTrack",
                    fileName = "1234_UniqueTrack.mp3",
                    sourceUrl = "content://media/external/audio/media/999",
                    downloadUrl = "content://media/external/audio/media/999",
                    sourceHost = "Device Music",
                    mediaType = "AUDIO",
                    qualityLabel = "Audio",
                    fileSizeBytes = songFile.length(),
                    downloadedBytes = songFile.length(),
                    localFilePath = null,
                    localUri = "content://media/external/audio/media/999",
                    folderCategory = "Music",
                    status = "COMPLETED",
                    isFavorite = true,
                    createdAt = 2000L
                )
            )

            val scanner = LocalMediaScanner(context, storageManager, downloadDao, mediaItemDao)
            val removed = scanner.deduplicateExistingLibrary()
            assertEquals(1, removed)

            val afterCleanup = downloadDao.getAllOnce()
            assertEquals(1, afterCleanup.size)
            assertTrue(afterCleanup.first().isFavorite)
            assertEquals(songFile.absolutePath, afterCleanup.first().localFilePath)

            // Running scan again must not re-add the existing file
            val addedOnRescan = scanner.scanAllAccessibleMedia(null, null)
            assertEquals(0, addedOnRescan)
            assertEquals(1, downloadDao.getAllOnce().size)

            songFile.delete()
        }
    }

    @Test
    fun updatesAndAdminScreen_rendersAuthGateAndSignInButton() {
        composeRule.setContent {
            SaveBoxTheme {
                com.traxxiontech.savebox.ui.screens.UpdatesAndAdminScreen(
                    onBack = {},
                    onOpenUrl = {},
                    onNotifyUserMessage = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("updates_auth_gate_card").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
    }
}
