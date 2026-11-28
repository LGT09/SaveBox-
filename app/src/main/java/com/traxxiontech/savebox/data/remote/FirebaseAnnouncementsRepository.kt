package com.traxxiontech.savebox.data.remote

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.Keep
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import com.google.firebase.Firebase
import com.traxxiontech.savebox.MainActivity
import com.traxxiontech.savebox.R
import com.traxxiontech.savebox.SaveBoxApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class AnnouncementCategory(val code: String, val label: String) {
    MESSAGE("MESSAGE", "Message"),
    UPDATE("UPDATE", "App Update"),
    NEW_VERSION("NEW_VERSION", "New Version");

    companion object {
        fun fromCode(raw: String?): AnnouncementCategory =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: MESSAGE
    }
}

@Keep
@IgnoreExtraProperties
data class AdminAnnouncement(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorLabel: String = "Traxxion Tech Admin",
    val category: String = AnnouncementCategory.MESSAGE.code,
    val title: String = "",
    val message: String = "",
    val published: Boolean = true,
    val versionName: String = "",
    val versionCode: Long = 0L,
    val changelog: String = "",
    val updateUrl: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): AnnouncementCategory = AnnouncementCategory.fromCode(category)

    fun effectiveTimestampMs(): Long = (createdAt ?: updatedAt)?.toDate()?.time ?: 0L
}

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class AnnouncementsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "traxxiontech@gmail.com"
        const val COLLECTION_ANNOUNCEMENTS = "app_announcements"
        const val COLLECTION_ADMINS = "admins"

        fun isBootstrappedAdminUser(email: String?, emailVerified: Boolean): Boolean {
            return emailVerified && email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
        }
    }

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing announcements.")
        }
        return uid
    }

    fun observePublishedAnnouncements(): Flow<List<AdminAnnouncement>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_ANNOUNCEMENTS)
                .whereEqualTo("published", true)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AdminAnnouncement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, COLLECTION_ANNOUNCEMENTS)
                    }
                    throw error
                }
        )
    }

    fun observeAllAnnouncementsForAdmin(): Flow<List<AdminAnnouncement>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_ANNOUNCEMENTS)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AdminAnnouncement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, COLLECTION_ANNOUNCEMENTS)
                    }
                    throw error
                }
        )
    }

    suspend fun checkIsAdmin(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (isBootstrappedAdminUser(email, emailVerified)) return true
        if (uid.isBlank() || auth.currentUser?.uid != uid) return false
        return try {
            db.collection(COLLECTION_ADMINS).document(uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$COLLECTION_ADMINS/$uid")
            false
        }
    }

    suspend fun publishAnnouncement(
        category: AnnouncementCategory,
        title: String,
        message: String,
        published: Boolean,
        versionName: String? = null,
        versionCode: Long? = null,
        changelog: String? = null,
        updateUrl: String? = null
    ): Result<Unit> {
        var docPath = COLLECTION_ANNOUNCEMENTS
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanMessage = message.trim()
            require(cleanTitle.length in 2..140) { "Title must be between 2 and 140 characters." }
            require(cleanMessage.length in 2..2000) { "Message must be between 2 and 2000 characters." }

            val cleanVersionName = versionName?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val cleanChangelog = changelog?.trim()?.takeIf { it.isNotEmpty() }?.take(2000)
            val cleanUpdateUrl = updateUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val cleanVersionCode = versionCode?.takeIf { it in 0L..999_999L }

            val docRef = db.collection(COLLECTION_ANNOUNCEMENTS).document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any>(
                "authorUid" to uid,
                "authorLabel" to "Traxxion Tech Admin",
                "category" to category.code,
                "title" to cleanTitle,
                "message" to cleanMessage,
                "published" to published,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            cleanVersionName?.let { payload["versionName"] = it }
            cleanVersionCode?.let { payload["versionCode"] = it }
            cleanChangelog?.let { payload["changelog"] = it }
            cleanUpdateUrl?.let { payload["updateUrl"] = it }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePublished(announcementId: String, published: Boolean): Result<Unit> {
        val docPath = "$COLLECTION_ANNOUNCEMENTS/$announcementId"
        return try {
            requireUserId()
            require(announcementId.isNotBlank()) { "Announcement ID cannot be blank" }
            db.collection(COLLECTION_ANNOUNCEMENTS).document(announcementId).update(
                mapOf(
                    "published" to published,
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

    suspend fun deleteAnnouncement(announcementId: String): Result<Unit> {
        val docPath = "$COLLECTION_ANNOUNCEMENTS/$announcementId"
        return try {
            requireUserId()
            require(announcementId.isNotBlank()) { "Announcement ID cannot be blank" }
            db.collection(COLLECTION_ANNOUNCEMENTS).document(announcementId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}

object UpdatesNotificationHelper {
    fun notifyAnnouncement(context: Context, announcement: AdminAnnouncement) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            announcement.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prefix = when (announcement.categoryEnum()) {
            AnnouncementCategory.NEW_VERSION -> {
                val ver = announcement.versionName.takeIf { it.isNotBlank() }?.let { " v$it" }.orEmpty()
                "New SaveBox Version$ver"
            }
            AnnouncementCategory.UPDATE -> "SaveBox Update"
            AnnouncementCategory.MESSAGE -> "SaveBox Notice"
        }

        val notification = NotificationCompat.Builder(context, SaveBoxApplication.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$prefix: ${announcement.title}")
            .setContentText(announcement.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(announcement.message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifyId = 7000 + (announcement.id.hashCode() and 0x0FFF)
        manager.notify(notifyId, notification)
    }
}
