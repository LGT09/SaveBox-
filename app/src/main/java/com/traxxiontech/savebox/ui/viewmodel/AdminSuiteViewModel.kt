package com.traxxiontech.savebox.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.traxxiontech.savebox.data.remote.AdminTelemetryRepository
import com.traxxiontech.savebox.data.remote.AnnouncementsRepository
import com.traxxiontech.savebox.data.remote.AppAnalyticsSummary
import com.traxxiontech.savebox.data.remote.PopOfferAccent
import com.traxxiontech.savebox.data.remote.PopOfferAd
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

sealed interface AnalyticsUiState {
    data object Loading : AnalyticsUiState
    data class Success(val summary: AppAnalyticsSummary) : AnalyticsUiState
    data class Error(val message: String) : AnalyticsUiState
}

sealed interface PopAdsUiState {
    data object Loading : PopAdsUiState
    data class Success(val items: List<PopOfferAd>) : PopAdsUiState
    data class Error(val message: String) : PopAdsUiState
}

class AdminSuiteViewModel(
    private val announcementsRepo: AnnouncementsRepository,
    private val telemetryRepo: AdminTelemetryRepository,
    private val currentUserId: String,
    private val userEmail: String?,
    private val emailVerified: Boolean
) : ViewModel() {

    private companion object {
        const val TAG = "AdminSuiteVM"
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
    val analyticsState: StateFlow<AnalyticsUiState> = kotlinx.coroutines.flow.combine(_isAdmin, _refreshTrigger) { admin, _ -> admin }
        .flatMapLatest { admin ->
            if (!admin) {
                flowOf<AnalyticsUiState>(
                    AnalyticsUiState.Error("Restricted to admin account (${AnnouncementsRepository.BOOTSTRAP_ADMIN_EMAIL}).")
                )
            } else {
                telemetryRepo.observeAnalyticsSummary()
                    .map<AppAnalyticsSummary, AnalyticsUiState> { AnalyticsUiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing app analytics", rootError)
                        emit(AnalyticsUiState.Error(rootError.message ?: "Failed to load app analytics"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AnalyticsUiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminPopAdsState: StateFlow<PopAdsUiState> = kotlinx.coroutines.flow.combine(_isAdmin, _refreshTrigger) { admin, _ -> admin }
        .flatMapLatest { admin ->
            if (!admin) {
                flowOf<PopAdsUiState>(PopAdsUiState.Success(emptyList()))
            } else {
                telemetryRepo.observeAllPopAdsForAdmin()
                    .map<List<PopOfferAd>, PopAdsUiState> { PopAdsUiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing pop ads", rootError)
                        emit(PopAdsUiState.Error(rootError.message ?: "Failed to load pop-up offer ads"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = PopAdsUiState.Loading
        )

    init {
        viewModelScope.launch {
            _isAdmin.value = announcementsRepo.checkIsAdmin(currentUserId, userEmail, emailVerified)
        }
    }

    fun refresh() {
        _refreshTrigger.value++
    }

    fun consumeStatusBanner() {
        _statusBanner.value = null
    }

    fun createPopOfferAd(
        badgeText: String,
        title: String,
        body: String,
        promoCode: String,
        ctaLabel: String,
        actionUrl: String,
        accent: PopOfferAccent,
        active: Boolean,
        onCreated: () -> Unit = {}
    ) {
        if (!_isAdmin.value) {
            _statusBanner.value = "Only ${AnnouncementsRepository.BOOTSTRAP_ADMIN_EMAIL} can publish custom pop ads."
            return
        }
        if (title.trim().length < 2) {
            _statusBanner.value = "Enter an offer headline (min 2 characters)."
            return
        }
        if (body.trim().length < 2) {
            _statusBanner.value = "Enter offer details (min 2 characters)."
            return
        }

        viewModelScope.launch {
            _isSubmitting.value = true
            val res = telemetryRepo.createPopOfferAd(
                badgeText = badgeText,
                title = title,
                body = body,
                promoCode = promoCode,
                ctaLabel = ctaLabel,
                actionUrl = actionUrl,
                accent = accent,
                active = active
            )
            _isSubmitting.value = false
            res.onSuccess {
                _statusBanner.value = if (active) {
                    "Special offer pop-up ad is now live for SaveBox users!"
                } else {
                    "Saved pop-up offer as draft."
                }
                onCreated()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to create pop-up offer ad."
            }
        }
    }

    fun togglePopAdActive(ad: PopOfferAd) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            telemetryRepo.togglePopAdActive(ad.id, !ad.active)
                .onSuccess {
                    _statusBanner.value = if (!ad.active) "Pop-up offer activated." else "Pop-up offer paused."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to update offer status."
                }
        }
    }

    fun deletePopAd(ad: PopOfferAd) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            telemetryRepo.deletePopAd(ad.id)
                .onSuccess { _statusBanner.value = "Pop-up offer removed." }
                .onFailure { err -> _statusBanner.value = err.localizedMessage ?: "Failed to remove offer." }
        }
    }
}
