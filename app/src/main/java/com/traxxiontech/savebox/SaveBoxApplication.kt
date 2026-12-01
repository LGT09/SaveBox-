package com.traxxiontech.savebox

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.google.firebase.FirebaseApp
import com.traxxiontech.savebox.ui.components.SaveBoxAdsManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class SaveBoxApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        const val CHANNEL_DOWNLOADS = "savebox_downloads"
        const val CHANNEL_PLAYBACK = "savebox_playback"
        const val CHANNEL_UPDATES = "savebox_updates"
    }

    override fun onCreate() {
        super.onCreate()
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }
        createNotificationChannels()
        appScope.launch {
            Handler(Looper.getMainLooper()).post {
                SaveBoxAdsManager.initialize(this@SaveBoxApplication)
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val downloadChannel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.download_channel_desc)
            }
            val playbackChannel = NotificationChannel(
                CHANNEL_PLAYBACK,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.playback_channel_desc)
            }
            val updatesChannel = NotificationChannel(
                CHANNEL_UPDATES,
                getString(R.string.updates_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.updates_channel_desc)
            }
            manager.createNotificationChannels(listOf(downloadChannel, playbackChannel, updatesChannel))
        }
    }
}
