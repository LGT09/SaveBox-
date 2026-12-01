package com.traxxiontech.savebox.data.status

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.traxxiontech.savebox.data.download.StorageManager
import com.traxxiontech.savebox.data.local.DownloadDao
import com.traxxiontech.savebox.data.local.DownloadEntity
import com.traxxiontech.savebox.data.local.MediaItem
import com.traxxiontech.savebox.data.local.MediaItemDao
import com.traxxiontech.savebox.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Google-Play-compliant media scanner that discovers Photos, Videos, Songs, and their cover art across:
 * 1) SaveBox app directories (Videos, Music, Images, Downloads, Favorites),
 * 2) Accessible MediaStore entries (no broad READ_MEDIA_* permissions required),
 * 3) Persistent user-granted SAF DocumentTree folders, and
 * 4) Zero-permission Photo Picker / File Picker imports.
 *
 * Includes strict deduplication by file path, content URI, source URL, and (normalized filename + size)
 * so picked or scanned media is never doubled in the Library.
 */
class LocalMediaScanner(
    private val context: Context,
    private val storageManager: StorageManager,
    private val downloadDao: DownloadDao,
    private val mediaItemDao: MediaItemDao
) {
    companion object {
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "3gp", "m4v", "avi")
        private val AUDIO_EXTS = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac")
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp")
        private val IMPORT_PREFIX_REGEX = Regex("""^(?:\d{1,5}_|IMP_)""")
        private const val MEDIASTORE_SCAN_LIMIT = 500

        fun normalizeNameKey(fileName: String): String {
            val trimmed = fileName.trim()
            val stripped = IMPORT_PREFIX_REGEX.replace(trimmed, "")
            return stripped.lowercase()
        }

        fun fingerprintKey(fileName: String, sizeBytes: Long): String? {
            if (sizeBytes <= 0L) return null
            val norm = normalizeNameKey(fileName)
            if (norm.isBlank()) return null
            return "$norm|$sizeBytes"
        }

        private fun normalizeEpochMs(rawTimestamp: Long): Long {
            if (rawTimestamp <= 0L) return 0L
            return if (rawTimestamp < 1_000_000_000_000L) rawTimestamp * 1000L else rawTimestamp
        }
    }

    private data class ExistingIndex(
        val pathsAndUris: MutableSet<String> = mutableSetOf(),
        val fingerprints: MutableSet<String> = mutableSetOf()
    ) {
        fun register(entity: DownloadEntity) {
            entity.localFilePath?.takeIf { it.isNotBlank() }?.let { pathsAndUris.add(it) }
            entity.localUri?.takeIf { it.isNotBlank() }?.let { pathsAndUris.add(it) }
            entity.sourceUrl.takeIf { it.isNotBlank() }?.let { pathsAndUris.add(it) }
            fingerprintKey(entity.fileName, entity.fileSizeBytes)?.let { fingerprints.add(it) }
        }

        fun contains(
            path: String? = null,
            uri: String? = null,
            sourceUrl: String? = null,
            fileName: String? = null,
            sizeBytes: Long = 0L
        ): Boolean {
            if (!path.isNullOrBlank() && path in pathsAndUris) return true
            if (!uri.isNullOrBlank() && uri in pathsAndUris) return true
            if (!sourceUrl.isNullOrBlank() && sourceUrl in pathsAndUris) return true
            if (!fileName.isNullOrBlank() && sizeBytes > 0L) {
                val fp = fingerprintKey(fileName, sizeBytes)
                if (fp != null && fp in fingerprints) return true
            }
            return false
        }
    }

    suspend fun deduplicateExistingLibrary(): Int = withContext(Dispatchers.IO) {
        val all = downloadDao.getAllOnce()
        val completed = all.filter { it.status == "COMPLETED" }
        if (completed.size <= 1) return@withContext 0

        val groups = linkedMapOf<String, MutableList<DownloadEntity>>()
        completed.forEach { entity ->
            val key = when {
                !entity.localFilePath.isNullOrBlank() -> "path:${entity.localFilePath}"
                entity.fileSizeBytes > 0L -> "fp:${normalizeNameKey(entity.fileName)}|${entity.fileSizeBytes}"
                !entity.localUri.isNullOrBlank() -> "uri:${entity.localUri}"
                else -> "id:${entity.id}"
            }
            groups.getOrPut(key) { mutableListOf() }.add(entity)
        }

        var removed = 0
        // Second-pass grouping: merge matching fingerprints where one has a local file path and another only has a MediaStore URI
        val byFingerprint = linkedMapOf<String, MutableList<DownloadEntity>>()
        val remaining = mutableListOf<DownloadEntity>()
        groups.values.forEach { bucket ->
            val winner = pickPreferredEntity(bucket)
            if (bucket.size > 1) {
                val anyFav = bucket.any { it.isFavorite }
                if (anyFav && !winner.isFavorite) {
                    downloadDao.setFavorite(winner.id, true)
                }
                bucket.filter { it.id != winner.id }.forEach { dup ->
                    downloadDao.deleteById(dup.id)
                    removed++
                }
            }
            val fp = fingerprintKey(winner.fileName, winner.fileSizeBytes)
            if (fp != null) {
                byFingerprint.getOrPut(fp) { mutableListOf() }.add(winner)
            } else {
                remaining.add(winner)
            }
        }

        byFingerprint.values.forEach { bucket ->
            if (bucket.size > 1) {
                val winner = pickPreferredEntity(bucket)
                val anyFav = bucket.any { it.isFavorite }
                if (anyFav && !winner.isFavorite) {
                    downloadDao.setFavorite(winner.id, true)
                }
                bucket.filter { it.id != winner.id }.forEach { dup ->
                    downloadDao.deleteById(dup.id)
                    removed++
                }
            }
        }
        removed
    }

    private fun pickPreferredEntity(candidates: List<DownloadEntity>): DownloadEntity {
        return candidates.maxWithOrNull(
            compareBy<DownloadEntity>(
                { if (!it.localFilePath.isNullOrBlank() && File(it.localFilePath).exists()) 1 else 0 },
                { if (it.isFavorite) 1 else 0 },
                { it.playCount },
                { it.createdAt }
            )
        ) ?: candidates.first()
    }

    suspend fun scanAllAccessibleMedia(
        primaryTreeUri: String?,
        secondaryTreeUri: String?
    ): Int = withContext(Dispatchers.IO) {
        deduplicateExistingLibrary()

        var indexedCount = 0
        val index = ExistingIndex().apply {
            downloadDao.getAllOnce().forEach { register(it) }
        }

        // 1. Scan SaveBox internal folders (Videos, Music, Images, Downloads, Favorites)
        val root = storageManager.getSaveBoxRootDir()
        val saveBoxRootPath = root.absolutePath
        StorageManager.ALL_SAVEBOX_FOLDERS.forEach { folder ->
            val dir = File(root, folder)
            dir.listFiles()?.filter { it.isFile && it.length() > 0L }?.forEach { file ->
                val ext = file.extension.lowercase()
                val mediaType = classifyExtension(ext) ?: return@forEach
                if (index.contains(
                        path = file.absolutePath,
                        uri = Uri.fromFile(file).toString(),
                        fileName = file.name,
                        sizeBytes = file.length()
                    )
                ) return@forEach

                val meta = extractMetadataFromFile(file, mediaType)
                val coverPath = meta.coverArtFilePath ?: if (mediaType == MediaType.IMAGE) file.absolutePath else null
                val title = meta.title ?: file.nameWithoutExtension
                val mime = mimeForType(mediaType, ext)
                val createdAt = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()

                val entity = DownloadEntity(
                    title = title,
                    fileName = file.name,
                    sourceUrl = file.absolutePath,
                    downloadUrl = file.absolutePath,
                    sourceHost = "SaveBox $folder",
                    mediaType = mediaType.name,
                    qualityLabel = "Local ${mediaType.label}",
                    author = meta.artist ?: "SaveBox",
                    thumbnailUrl = coverPath,
                    durationMs = meta.durationMs,
                    fileSizeBytes = file.length(),
                    downloadedBytes = file.length(),
                    localFilePath = file.absolutePath,
                    localUri = Uri.fromFile(file).toString(),
                    folderCategory = folder,
                    status = "COMPLETED",
                    isFavorite = folder == "Favorites",
                    createdAt = createdAt
                )
                downloadDao.insert(entity)
                mediaItemDao.upsert(
                    MediaItem(
                        title = title,
                        url = file.absolutePath,
                        filePath = file.absolutePath,
                        coverArtPath = coverPath,
                        mediaType = mediaType.name,
                        mimeType = mime,
                        author = meta.artist,
                        qualityLabel = "Local ${mediaType.label}",
                        durationMs = meta.durationMs,
                        fileSizeBytes = file.length(),
                        timestamp = createdAt
                    )
                )
                index.register(entity)
                indexedCount++
            }
        }

        // 2. Query accessible MediaStore collections (device Music, Videos, Photos — latest first)
        indexedCount += scanMediaStoreAudio(index, saveBoxRootPath)
        indexedCount += scanMediaStoreVisual(
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.VIDEO,
            defaultFolder = "Videos",
            index = index,
            saveBoxRootPath = saveBoxRootPath
        )
        indexedCount += scanMediaStoreVisual(
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.IMAGE,
            defaultFolder = "Images",
            index = index,
            saveBoxRootPath = saveBoxRootPath
        )

        // 3. Recursively scan any user-granted SAF folders
        listOfNotNull(primaryTreeUri, secondaryTreeUri).forEachIndexed { idx, uriStr ->
            indexedCount += scanSafTree(uriStr, if (idx == 0) "Linked Folder" else "Folder #2", index)
        }

        indexedCount
    }

    private suspend fun scanMediaStoreAudio(index: ExistingIndex, saveBoxRootPath: String): Int {
        var added = 0
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DATA
        )
        val selection = buildString {
            append("${MediaStore.Audio.Media.SIZE} > 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                append(" AND ${MediaStore.Audio.Media.IS_PENDING} = 0")
            }
        }
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC, ${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val dateModCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                var count = 0
                while (cursor.moveToNext() && count < MEDIASTORE_SCAN_LIMIT) {
                    count++
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                    val displayName = cursor.getString(nameCol) ?: "Audio_$id.mp3"
                    val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val accessiblePath = rawPath?.takeIf { File(it).exists() && File(it).canRead() }

                    if (rawPath != null && rawPath.startsWith(saveBoxRootPath)) continue
                    if (index.contains(
                            path = rawPath,
                            uri = contentUri,
                            fileName = displayName,
                            sizeBytes = sizeBytes
                        )
                    ) continue

                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.')
                    val artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val albumId = cursor.getLong(albumCol)
                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val dateAddedMs = normalizeEpochMs(cursor.getLong(dateAddedCol))
                    val dateModMs = if (dateModCol >= 0) normalizeEpochMs(cursor.getLong(dateModCol)) else 0L
                    val createdAt = maxOf(dateAddedMs, dateModMs).takeIf { it > 0L } ?: System.currentTimeMillis()

                    val coverPath = extractEmbeddedArtFromUri(Uri.parse(contentUri), "ms_audio_$id")
                        ?: if (albumId > 0L) {
                            ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()
                        } else null

                    val entity = DownloadEntity(
                        title = title,
                        fileName = displayName,
                        sourceUrl = contentUri,
                        downloadUrl = contentUri,
                        sourceHost = "Device Music",
                        mediaType = MediaType.AUDIO.name,
                        qualityLabel = "Audio",
                        author = artist,
                        thumbnailUrl = coverPath,
                        durationMs = durationMs,
                        fileSizeBytes = sizeBytes,
                        downloadedBytes = sizeBytes,
                        localFilePath = accessiblePath,
                        localUri = contentUri,
                        folderCategory = "Music",
                        status = "COMPLETED",
                        createdAt = createdAt
                    )
                    downloadDao.insert(entity)
                    mediaItemDao.upsert(
                        MediaItem(
                            title = title,
                            url = contentUri,
                            filePath = accessiblePath ?: contentUri,
                            coverArtPath = coverPath,
                            mediaType = MediaType.AUDIO.name,
                            mimeType = mime,
                            author = artist,
                            qualityLabel = "Audio",
                            durationMs = durationMs,
                            fileSizeBytes = sizeBytes,
                            timestamp = createdAt
                        )
                    )
                    index.register(entity)
                    added++
                }
            }
        }
        return added
    }

    private suspend fun scanMediaStoreVisual(
        collection: Uri,
        mediaType: MediaType,
        defaultFolder: String,
        index: ExistingIndex,
        saveBoxRootPath: String
    ): Int {
        var added = 0
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATA
        )
        val selection = buildString {
            append("${MediaStore.MediaColumns.SIZE} > 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                append(" AND ${MediaStore.MediaColumns.IS_PENDING} = 0")
            }
        }
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC, ${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val dateModCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)

                var count = 0
                while (cursor.moveToNext() && count < MEDIASTORE_SCAN_LIMIT) {
                    count++
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()
                    val name = cursor.getString(nameCol) ?: "${mediaType.label}_$id"
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val accessiblePath = rawPath?.takeIf { File(it).exists() && File(it).canRead() }

                    if (rawPath != null && rawPath.startsWith(saveBoxRootPath)) continue
                    if (index.contains(
                            path = rawPath,
                            uri = contentUri,
                            fileName = name,
                            sizeBytes = size
                        )
                    ) continue

                    val title = name.substringBeforeLast('.')
                    val mime = cursor.getString(mimeCol) ?: mimeForType(mediaType, name.substringAfterLast('.', ""))
                    val dateAddedMs = normalizeEpochMs(cursor.getLong(dateAddedCol))
                    val dateModMs = if (dateModCol >= 0) normalizeEpochMs(cursor.getLong(dateModCol)) else 0L
                    val createdAt = maxOf(dateAddedMs, dateModMs).takeIf { it > 0L } ?: System.currentTimeMillis()

                    val entity = DownloadEntity(
                        title = title,
                        fileName = name,
                        sourceUrl = contentUri,
                        downloadUrl = contentUri,
                        sourceHost = "Device $defaultFolder",
                        mediaType = mediaType.name,
                        qualityLabel = mediaType.label,
                        author = "Device Storage",
                        thumbnailUrl = contentUri,
                        fileSizeBytes = size,
                        downloadedBytes = size,
                        localFilePath = accessiblePath,
                        localUri = contentUri,
                        folderCategory = defaultFolder,
                        status = "COMPLETED",
                        createdAt = createdAt
                    )
                    downloadDao.insert(entity)
                    mediaItemDao.upsert(
                        MediaItem(
                            title = title,
                            url = contentUri,
                            filePath = accessiblePath ?: contentUri,
                            coverArtPath = contentUri,
                            mediaType = mediaType.name,
                            mimeType = mime,
                            qualityLabel = mediaType.label,
                            fileSizeBytes = size,
                            timestamp = createdAt
                        )
                    )
                    index.register(entity)
                    added++
                }
            }
        }
        return added
    }

    private suspend fun scanSafTree(
        uriString: String,
        sourceLabel: String,
        index: ExistingIndex
    ): Int {
        var added = 0
        runCatching {
            val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(uriString)) ?: return 0
            if (!rootDoc.canRead()) return 0

            val queue = ArrayDeque<DocumentFile>()
            queue.add(rootDoc)
            var visitedDirs = 0

            while (queue.isNotEmpty() && visitedDirs < 25 && added < 300) {
                val dir = queue.removeFirst()
                visitedDirs++
                dir.listFiles().forEach { doc ->
                    val name = doc.name ?: return@forEach
                    if (doc.isDirectory && !name.startsWith(".")) {
                        queue.add(doc)
                        return@forEach
                    }
                    if (!doc.isFile || name.startsWith(".")) return@forEach

                    val ext = name.substringAfterLast('.', "").lowercase()
                    val mime = doc.type.orEmpty()
                    val mediaType = classifyMimeOrExt(mime, ext) ?: return@forEach
                    val uriStr = doc.uri.toString()
                    val docLen = doc.length()

                    if (index.contains(
                            uri = uriStr,
                            sourceUrl = uriStr,
                            fileName = name,
                            sizeBytes = docLen
                        )
                    ) return@forEach

                    val title = name.substringBeforeLast('.')
                    val folder = storageManager.resolveTargetFolder(mediaType, null)
                    val meta = if (mediaType == MediaType.AUDIO || mediaType == MediaType.VIDEO) {
                        extractMetadataFromUri(doc.uri, "saf_${name.hashCode()}", mediaType)
                    } else LocalMeta()

                    val coverPath = meta.coverArtFilePath ?: if (mediaType != MediaType.AUDIO) uriStr else null
                    val createdAt = doc.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()

                    val entity = DownloadEntity(
                        title = meta.title ?: title,
                        fileName = name,
                        sourceUrl = uriStr,
                        downloadUrl = uriStr,
                        sourceHost = sourceLabel,
                        mediaType = mediaType.name,
                        qualityLabel = "Device ${mediaType.label}",
                        author = meta.artist ?: sourceLabel,
                        thumbnailUrl = coverPath,
                        durationMs = meta.durationMs,
                        fileSizeBytes = docLen,
                        downloadedBytes = docLen,
                        localFilePath = null,
                        localUri = uriStr,
                        folderCategory = folder,
                        status = "COMPLETED",
                        createdAt = createdAt
                    )
                    downloadDao.insert(entity)
                    mediaItemDao.upsert(
                        MediaItem(
                            title = meta.title ?: title,
                            url = uriStr,
                            filePath = uriStr,
                            coverArtPath = coverPath,
                            mediaType = mediaType.name,
                            mimeType = mime.ifBlank { mimeForType(mediaType, ext) },
                            author = meta.artist,
                            qualityLabel = "Device ${mediaType.label}",
                            durationMs = meta.durationMs,
                            fileSizeBytes = docLen,
                            timestamp = createdAt
                        )
                    )
                    index.register(entity)
                    added++
                }
            }
        }
        return added
    }

    /**
     * Imports user-picked URIs from the zero-permission Android Photo Picker or System File Picker,
     * saves them into SaveBox folders without creating duplicate entries, extracts cover art/duration,
     * and indexes them in Room with latest timestamps.
     */
    suspend fun importPickedMediaUris(
        uris: List<Uri>,
        mediaTypeHint: MediaType? = null
    ): List<DownloadEntity> = withContext(Dispatchers.IO) {
        val imported = mutableListOf<DownloadEntity>()
        val index = ExistingIndex().apply {
            downloadDao.getAllOnce().forEach { register(it) }
        }

        uris.forEach { uri ->
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri).orEmpty()
                val (rawNameQuery, sourceSize) = queryDisplayNameAndSize(uri)
                val rawName = rawNameQuery ?: "media_${System.currentTimeMillis()}"
                val ext = rawName.substringAfterLast('.', "").lowercase().ifBlank {
                    when {
                        mime.startsWith("audio/") -> "mp3"
                        mime.startsWith("image/") -> "jpg"
                        else -> "mp4"
                    }
                }
                val finalName = if (rawName.contains('.')) rawName else "$rawName.$ext"

                // Prevent doubling: check if URI or (filename + size) already exists in Library
                if (index.contains(
                        uri = uri.toString(),
                        sourceUrl = uri.toString(),
                        fileName = finalName,
                        sizeBytes = sourceSize
                    )
                ) {
                    return@runCatching
                }

                val mediaType = mediaTypeHint ?: classifyMimeOrExt(mime, ext) ?: MediaType.VIDEO
                val folder = storageManager.resolveTargetFolder(mediaType, null)
                val destFile = resolveUniqueTargetFile(folder, finalName, sourceSize)

                // If resolveUniqueTargetFile matched an identical file already on disk, avoid duplicating
                if (destFile.exists() && destFile.length() > 0L && (sourceSize <= 0L || destFile.length() == sourceSize)) {
                    if (index.contains(path = destFile.absolutePath, fileName = destFile.name, sizeBytes = destFile.length())) {
                        return@runCatching
                    }
                } else {
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    } ?: return@runCatching
                }

                // Final size-based duplicate guard in case sourceSize wasn't reported by provider
                if (index.contains(path = destFile.absolutePath, fileName = destFile.name, sizeBytes = destFile.length())) {
                    return@runCatching
                }

                val meta = extractMetadataFromFile(destFile, mediaType)
                val coverPath = meta.coverArtFilePath ?: if (mediaType == MediaType.IMAGE) destFile.absolutePath else null
                val title = meta.title ?: rawName.substringBeforeLast('.')
                val nowMs = System.currentTimeMillis()

                val entity = DownloadEntity(
                    title = title,
                    fileName = destFile.name,
                    sourceUrl = uri.toString(),
                    downloadUrl = uri.toString(),
                    sourceHost = "Device Import",
                    mediaType = mediaType.name,
                    qualityLabel = "Imported ${mediaType.label}",
                    author = meta.artist ?: "Device",
                    thumbnailUrl = coverPath,
                    durationMs = meta.durationMs,
                    fileSizeBytes = destFile.length(),
                    downloadedBytes = destFile.length(),
                    localFilePath = destFile.absolutePath,
                    localUri = Uri.fromFile(destFile).toString(),
                    folderCategory = folder,
                    status = "COMPLETED",
                    createdAt = nowMs
                )
                val id = downloadDao.insert(entity)
                mediaItemDao.upsert(
                    MediaItem(
                        title = title,
                        url = uri.toString(),
                        filePath = destFile.absolutePath,
                        coverArtPath = coverPath,
                        mediaType = mediaType.name,
                        mimeType = mime.ifBlank { mimeForType(mediaType, ext) },
                        author = meta.artist,
                        qualityLabel = "Imported ${mediaType.label}",
                        durationMs = meta.durationMs,
                        fileSizeBytes = destFile.length(),
                        timestamp = nowMs
                    )
                )
                val saved = entity.copy(id = id)
                index.register(saved)
                imported.add(saved)
            }
        }
        imported
    }

    private fun resolveUniqueTargetFile(folder: String, fileName: String, expectedSize: Long): File {
        val candidate = storageManager.getTargetFile(folder, fileName)
        if (!candidate.exists()) return candidate
        if (expectedSize > 0L && candidate.length() == expectedSize) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "")
        var counter = 1
        while (counter < 100) {
            val numbered = if (ext.isNotBlank()) "${base}_$counter.$ext" else "${base}_$counter"
            val nextFile = storageManager.getTargetFile(folder, numbered)
            if (!nextFile.exists()) return nextFile
            counter++
        }
        return storageManager.getTargetFile(folder, "${base}_${System.currentTimeMillis()}.$ext")
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String?, Long> {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    val name = if (nameIdx >= 0) c.getString(nameIdx) else null
                    val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 0L
                    name to size
                } else null to 0L
            } ?: (null to 0L)
        }.getOrDefault(null to 0L)
    }

    private data class LocalMeta(
        val title: String? = null,
        val artist: String? = null,
        val durationMs: Long = 0L,
        val coverArtFilePath: String? = null
    )

    private fun extractMetadataFromFile(file: File, mediaType: MediaType): LocalMeta {
        if (mediaType == MediaType.IMAGE) return LocalMeta(coverArtFilePath = file.absolutePath)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val art = retriever.embeddedPicture
            val coverPath = if (art != null && art.isNotEmpty()) {
                val outFile = File(storageManager.getCoversDir(), "art_${file.nameWithoutExtension.hashCode()}.jpg")
                FileOutputStream(outFile).use { it.write(art) }
                outFile.absolutePath
            } else null
            LocalMeta(title = title, artist = artist, durationMs = dur, coverArtFilePath = coverPath)
        } catch (_: Throwable) {
            LocalMeta()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractMetadataFromUri(uri: Uri, key: String, mediaType: MediaType): LocalMeta {
        if (mediaType == MediaType.IMAGE) return LocalMeta(coverArtFilePath = uri.toString())
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val art = retriever.embeddedPicture
            val coverPath = if (art != null && art.isNotEmpty()) {
                val outFile = File(storageManager.getCoversDir(), "art_$key.jpg")
                FileOutputStream(outFile).use { it.write(art) }
                outFile.absolutePath
            } else null
            LocalMeta(title = title, artist = artist, durationMs = dur, coverArtFilePath = coverPath)
        } catch (_: Throwable) {
            LocalMeta()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractEmbeddedArtFromUri(uri: Uri, key: String): String? {
        val outFile = File(storageManager.getCoversDir(), "art_$key.jpg")
        if (outFile.exists() && outFile.length() > 0L) return outFile.absolutePath
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val art = retriever.embeddedPicture
            if (art != null && art.isNotEmpty()) {
                FileOutputStream(outFile).use { it.write(art) }
                outFile.absolutePath
            } else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun classifyExtension(ext: String): MediaType? = when {
        ext in VIDEO_EXTS -> MediaType.VIDEO
        ext in AUDIO_EXTS -> MediaType.AUDIO
        ext in IMAGE_EXTS -> MediaType.IMAGE
        else -> null
    }

    private fun classifyMimeOrExt(mime: String, ext: String): MediaType? = when {
        mime.startsWith("video/", true) -> MediaType.VIDEO
        mime.startsWith("audio/", true) -> MediaType.AUDIO
        mime.startsWith("image/", true) -> MediaType.IMAGE
        else -> classifyExtension(ext)
    }

    private fun mimeForType(type: MediaType, ext: String): String = when (type) {
        MediaType.VIDEO -> if (ext == "webm") "video/webm" else "video/mp4"
        MediaType.AUDIO -> if (ext == "m4a") "audio/mp4" else "audio/mpeg"
        MediaType.IMAGE -> if (ext == "png") "image/png" else "image/jpeg"
    }
}
