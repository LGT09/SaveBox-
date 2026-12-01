package com.traxxiontech.savebox.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import com.traxxiontech.savebox.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max

enum class PopOfferAccent(val code: String, val label: String) {
    CYAN("CYAN", "Pearl Cyan"),
    EMERALD("EMERALD", "Mint Emerald"),
    AMBER("AMBER", "Gold Offer"),
    ROSE("ROSE", "Coral Rose");

    companion object {
        fun fromCode(raw: String?): PopOfferAccent =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: CYAN
    }
}

@Keep
@IgnoreExtraProperties
data class PopOfferAd(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val badgeText: String = "SPECIAL OFFER",
    val title: String = "",
    val body: String = "",
    val promoCode: String = "",
    val ctaLabel: String = "Claim Offer",
    val actionUrl: String = "",
    val accentStyle: String = PopOfferAccent.CYAN.code,
    val active: Boolean = true,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun accentEnum(): PopOfferAccent = PopOfferAccent.fromCode(accentStyle)

    fun effectiveTimestampMs(): Long = (updatedAt ?: createdAt)?.toDate()?.time ?: 0L
}

@Keep
@IgnoreExtraProperties
data class UserMetric(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayLabel: String = "SaveBox User",
    val downloadsCount: Long = 0L,
    val totalTimeInAppMs: Long = 0L,
    val sessionsCount: Long = 0L,
    val appVersion: String = "1.0",
    @com.google.firebase.firestore.ServerTimestamp val lastActiveAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null
)

data class AppAnalyticsSummary(
    val totalUsers: Int = 0,
    val totalDownloads: Long = 0L,
    val totalTimeInAppMs: Long = 0L,
    val avgTimePerUserMs: Long = 0L,
    val totalSessions: Long = 0L,
    val activeLast24hUsers: Int = 0,
    val users: List<UserMetric> = emptyList()
)

class AdminTelemetryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val COLLECTION_USER_METRICS = "user_metrics"
        const val COLLECTION_POP_ADS = "pop_ads"

        fun formatDurationHuman(ms: Long): String {
            if (ms <= 0L) return "0m"
            val totalSeconds = ms / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return when {
                hours > 0L -> "${hours}h ${minutes}m"
                minutes > 0L -> "${minutes}m ${seconds}s"
                else -> "${seconds}s"
            }
        }
    }

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Google Sign-In required to sync SaveBox data.")
        }
        return uid
    }

    suspend fun syncOwnMetrics(
        localDownloadsCount: Int,
        localTimeInAppMs: Long,
        localSessionsCount: Int,
        appVersion: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val docPath = "$COLLECTION_USER_METRICS/$uid"
        return try {
            val docRef = db.collection(COLLECTION_USER_METRICS).document(uid)
            val existing = docRef.get().await()
            val safeLabel = (user.displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: user.email?.substringBefore("@")?.takeIf { it.isNotEmpty() }
                ?: "SaveBox User").take(80)
            val safeVersion = appVersion.trim().ifBlank { "1.0" }.take(40)

            if (!existing.exists()) {
                val payload = mapOf(
                    "uid" to uid,
                    "displayLabel" to safeLabel,
                    "downloadsCount" to localDownloadsCount.coerceAtLeast(0).toLong(),
                    "totalTimeInAppMs" to localTimeInAppMs.coerceAtLeast(0L),
                    "sessionsCount" to localSessionsCount.coerceAtLeast(1).toLong(),
                    "appVersion" to safeVersion,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val remoteDownloads = existing.getLong("downloadsCount") ?: 0L
                val remoteTimeMs = existing.getLong("totalTimeInAppMs") ?: 0L
                val remoteSessions = existing.getLong("sessionsCount") ?: 0L

                val mergedDownloads = max(remoteDownloads, localDownloadsCount.toLong()).coerceIn(0L, 10_000_000L)
                val mergedTimeMs = max(remoteTimeMs, localTimeInAppMs).coerceIn(0L, 999_999_999_999L)
                val mergedSessions = max(remoteSessions, localSessionsCount.toLong()).coerceIn(0L, 10_000_000L)

                docRef.update(
                    mapOf(
                        "displayLabel" to safeLabel,
                        "downloadsCount" to mergedDownloads,
                        "totalTimeInAppMs" to mergedTimeMs,
                        "sessionsCount" to mergedSessions,
                        "appVersion" to safeVersion,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = OperationType.WRITE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    fun observeAnalyticsSummary(): Flow<AppAnalyticsSummary> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_USER_METRICS)
                .limit(500)
                .snapshots()
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        UserMetric::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastActiveAt ?: Timestamp(0, 0) }
                    val totalUsers = list.size
                    val totalDownloads = list.sumOf { it.downloadsCount }
                    val totalTime = list.sumOf { it.totalTimeInAppMs }
                    val totalSessions = list.sumOf { it.sessionsCount }
                    val cutoffMs = System.currentTimeMillis() - 24 * 60 * 60_000L
                    val active24h = list.count { (it.lastActiveAt?.toDate()?.time ?: 0L) >= cutoffMs }
                    AppAnalyticsSummary(
                        totalUsers = totalUsers,
                        totalDownloads = totalDownloads,
                        totalTimeInAppMs = totalTime,
                        avgTimePerUserMs = if (totalUsers > 0) totalTime / totalUsers else 0L,
                        totalSessions = totalSessions,
                        activeLast24hUsers = active24h,
                        users = list
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, COLLECTION_USER_METRICS)
                    }
                    throw error
                }
        )
    }

    fun observeActivePopAds(): Flow<List<PopOfferAd>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_POP_ADS)
                .whereEqualTo("active", true)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PopOfferAd::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, COLLECTION_POP_ADS)
                    }
                    throw error
                }
        )
    }

    fun observeAllPopAdsForAdmin(): Flow<List<PopOfferAd>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_POP_ADS)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PopOfferAd::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, COLLECTION_POP_ADS)
                    }
                    throw error
                }
        )
    }

    suspend fun createPopOfferAd(
        badgeText: String,
        title: String,
        body: String,
        promoCode: String?,
        ctaLabel: String,
        actionUrl: String?,
        accent: PopOfferAccent,
        active: Boolean
    ): Result<Unit> {
        var docPath = COLLECTION_POP_ADS
        return try {
            val uid = requireUserId()
            val cleanBadge = badgeText.trim().ifBlank { "SPECIAL OFFER" }.take(40)
            val cleanTitle = title.trim()
            val cleanBody = body.trim()
            val cleanCta = ctaLabel.trim().ifBlank { "Claim Offer" }.take(40)
            require(cleanTitle.length in 2..120) { "Offer headline must be 2 to 120 characters." }
            require(cleanBody.length in 2..1000) { "Offer details must be 2 to 1000 characters." }
            require(cleanCta.length >= 2) { "Button text must be at least 2 characters." }

            val cleanPromo = promoCode?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val cleanActionUrl = actionUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500)

            val docRef = db.collection(COLLECTION_POP_ADS).document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any>(
                "authorUid" to uid,
                "badgeText" to cleanBadge,
                "title" to cleanTitle,
                "body" to cleanBody,
                "ctaLabel" to cleanCta,
                "accentStyle" to accent.code,
                "active" to active,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            cleanPromo?.let { payload["promoCode"] = it }
            cleanActionUrl?.let { payload["actionUrl"] = it }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePopAdActive(popAdId: String, active: Boolean): Result<Unit> {
        val docPath = "$COLLECTION_POP_ADS/$popAdId"
        return try {
            requireUserId()
            require(popAdId.isNotBlank()) { "Pop Ad ID cannot be blank" }
            db.collection(COLLECTION_POP_ADS).document(popAdId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePopAd(popAdId: String): Result<Unit> {
        val docPath = "$COLLECTION_POP_ADS/$popAdId"
        return try {
            requireUserId()
            require(popAdId.isNotBlank()) { "Pop Ad ID cannot be blank" }
            db.collection(COLLECTION_POP_ADS).document(popAdId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
