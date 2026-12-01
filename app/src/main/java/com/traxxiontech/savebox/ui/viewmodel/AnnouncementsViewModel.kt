package com.traxxiontech.savebox.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.traxxiontech.savebox.data.remote.AdminAnnouncement
import com.traxxiontech.savebox.data.remote.AnnouncementCategory
import com.traxxiontech.savebox.data.remote.AnnouncementsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AnnouncementsUiState {
    data object Loading : AnnouncementsUiState
    data class Success(val items: List<AdminAnnouncement>) : AnnouncementsUiState
    data class Error(val message: String) : AnnouncementsUiState
}

class AnnouncementsViewModel(
    private val repository: AnnouncementsRepository,
    private val currentUserId: String,
    private val userEmail: String?,
    private val emailVerified: Boolean
) : ViewModel() {

    private companion object {
        const val TAG = "AnnouncementsVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private val _isAdmin = MutableStateFlow(
        AnnouncementsRepository.isBootstrappedAdminUser(userEmail, emailVerified)
    )
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _refreshTrigger = MutableStateFlow(0)

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val publishedState: StateFlow<AnnouncementsUiState> = _refreshTrigger
        .flatMapLatest {
            repository.observePublishedAnnouncements()
                .map<List<AdminAnnouncement>, AnnouncementsUiState> { AnnouncementsUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing published announcements", rootError)
                    emit(AnnouncementsUiState.Error(rootError.message ?: "Failed to load updates"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AnnouncementsUiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminFeedState: StateFlow<AnnouncementsUiState> = kotlinx.coroutines.flow.combine(_isAdmin, _refreshTrigger) { admin, _ -> admin }
        .flatMapLatest { admin ->
            if (!admin) {
                flowOf<AnnouncementsUiState>(AnnouncementsUiState.Success(emptyList()))
            } else {
                repository.observeAllAnnouncementsForAdmin()
                    .map<List<AdminAnnouncement>, AnnouncementsUiState> { AnnouncementsUiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing admin announcements", rootError)
                        emit(AnnouncementsUiState.Error(rootError.message ?: "Failed to load admin console"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AnnouncementsUiState.Loading
        )

    init {
        viewModelScope.launch {
            val verifiedAdmin = repository.checkIsAdmin(currentUserId, userEmail, emailVerified)
            _isAdmin.value = verifiedAdmin
        }
    }

    fun refresh() {
        _refreshTrigger.value++
    }

    fun consumeStatusBanner() {
        _statusBanner.value = null
    }

    fun publishBroadcast(
        category: AnnouncementCategory,
        title: String,
        message: String,
        published: Boolean,
        versionName: String,
        versionCodeText: String,
        changelog: String,
        updateUrl: String,
        onPublishedSuccess: () -> Unit = {}
    ) {
        if (!_isAdmin.value) {
            _statusBanner.value = "Admin authorization required to broadcast updates."
            return
        }
        val cleanTitle = title.trim()
        val cleanMessage = message.trim()
        if (cleanTitle.length < 2) {
            _statusBanner.value = "Please enter a title (at least 2 characters)."
            return
        }
        if (cleanMessage.length < 2) {
            _statusBanner.value = "Please enter a message (at least 2 characters)."
            return
        }
        val parsedVersionCode = versionCodeText.trim().toLongOrNull()

        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.publishAnnouncement(
                category = category,
                title = cleanTitle,
                message = cleanMessage,
                published = published,
                versionName = versionName,
                versionCode = parsedVersionCode,
                changelog = changelog,
                updateUrl = updateUrl
            )
            _isSubmitting.value = false
            result.onSuccess {
                _statusBanner.value = if (published) {
                    "Broadcast published to all SaveBox users."
                } else {
                    "Saved draft to Admin Studio."
                }
                onPublishedSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to publish announcement."
            }
        }
    }

    fun togglePublished(announcement: AdminAnnouncement) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            val result = repository.togglePublished(announcement.id, !announcement.published)
            result.onSuccess {
                _statusBanner.value = if (!announcement.published) "Announcement is now live." else "Announcement unpublished."
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to update visibility."
            }
        }
    }

    fun deleteAnnouncement(announcement: AdminAnnouncement) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            val result = repository.deleteAnnouncement(announcement.id)
            result.onSuccess {
                _statusBanner.value = "Announcement deleted."
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to delete announcement."
            }
        }
    }
}
