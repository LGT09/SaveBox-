package com.traxxiontech.savebox.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.traxxiontech.savebox.data.download.StorageManager
import com.traxxiontech.savebox.data.local.DownloadEntity
import java.io.File
import java.nio.charset.Charset

data class LrcLyricLine(
    val timeMs: Long,
    val text: String
)

data class ParsedLyrics(
    val lines: List<LrcLyricLine>,
    val isSynced: Boolean,
    val rawText: String,
    val title: String? = null,
    val artist: String? = null,
    val sourceLabel: String = ".lrc"
)

object LrcParser {

    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val META_TAG_REGEX = Regex("""^\[(ti|ar|al|by|offset|re|ve):(.*)]$""", RegexOption.IGNORE_CASE)
    private val LEADING_DIGITS_REGEX = Regex("""^(?:\d{1,5}_|IMP_)""")

    fun parse(rawInput: String, sourceLabel: String = ".lrc"): ParsedLyrics? {
        val cleaned = rawInput.removePrefix("\uFEFF").trim()
        if (cleaned.isBlank()) return null

        var offsetMs = 0L
        var metaTitle: String? = null
        var metaArtist: String? = null
        val timedEntries = mutableListOf<LrcLyricLine>()
        val plainLines = mutableListOf<LrcLyricLine>()

        cleaned.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            val metaMatch = META_TAG_REGEX.matchEntire(line)
            if (metaMatch != null) {
                val tag = metaMatch.groupValues[1].lowercase()
                val value = metaMatch.groupValues[2].trim()
                when (tag) {
                    "offset" -> offsetMs = value.toLongOrNull() ?: 0L
                    "ti" -> if (value.isNotBlank()) metaTitle = value
                    "ar" -> if (value.isNotBlank()) metaArtist = value
                }
                return@forEach
            }

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val textOnly = TIMESTAMP_REGEX.replace(line, "").trim()
                if (textOnly.isNotEmpty()) {
                    matches.forEach { m ->
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracStr = m.groupValues[3]
                        val fracMs = when (fracStr.length) {
                            0 -> 0L
                            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                            else -> fracStr.take(3).toLongOrNull() ?: 0L
                        }
                        val totalMs = ((min * 60_000L) + (sec * 1_000L) + fracMs - offsetMs).coerceAtLeast(0L)
                        timedEntries.add(LrcLyricLine(timeMs = totalMs, text = textOnly))
                    }
                }
            } else if (!line.startsWith("[") || !line.endsWith("]")) {
                plainLines.add(LrcLyricLine(timeMs = -1L, text = line))
            }
        }

        return if (timedEntries.isNotEmpty()) {
            ParsedLyrics(
                lines = timedEntries.sortedBy { it.timeMs },
                isSynced = true,
                rawText = cleaned,
                title = metaTitle,
                artist = metaArtist,
                sourceLabel = sourceLabel
            )
        } else if (plainLines.isNotEmpty()) {
            ParsedLyrics(
                lines = plainLines,
                isSynced = false,
                rawText = cleaned,
                title = metaTitle,
                artist = metaArtist,
                sourceLabel = sourceLabel
            )
        } else {
            null
        }
    }

    fun findActiveLineIndex(lines: List<LrcLyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            val t = lines[i].timeMs
            if (t < 0L) return -1
            if (t <= positionMs + 150L) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    fun normalizeMatchKey(name: String): String {
        val noExt = name.substringBeforeLast('.')
        val stripped = LEADING_DIGITS_REGEX.replace(noExt, "")
        return stripped.lowercase().replace(Regex("""[^a-z0-9]"""), "")
    }

    fun candidateKeysForTrack(track: DownloadEntity): Set<String> {
        val keys = linkedSetOf<String>()
        listOf(
            track.fileName.substringBeforeLast('.'),
            track.title,
            track.localFilePath?.let { File(it).nameWithoutExtension }
        ).filterNotNull().forEach { raw ->
            val k = normalizeMatchKey(raw)
            if (k.isNotBlank()) keys.add(k)
        }
        return keys
    }

    fun resolveLyricsForTrack(context: Context, track: DownloadEntity): ParsedLyrics? {
        val storage = StorageManager(context)
        val keys = candidateKeysForTrack(track)
        val lyricsDir = storage.getLyricsDir()

        // 1. Track-specific cached/imported .lrc in SaveBox/Lyrics
        val idFile = File(lyricsDir, "track_${track.id}.lrc")
        if (idFile.exists() && idFile.isFile) {
            readTextFileSafely(idFile)?.let { parse(it, idFile.name) }?.let { return it }
        }

        // 2. Sibling .lrc file right next to localFilePath
        track.localFilePath?.let { path ->
            val audioFile = File(path)
            val parent = audioFile.parentFile
            if (parent != null && parent.exists() && parent.isDirectory) {
                val exactSibling = File(parent, "${audioFile.nameWithoutExtension}.lrc")
                if (exactSibling.exists() && exactSibling.isFile) {
                    readTextFileSafely(exactSibling)?.let { parse(it, exactSibling.name) }?.let { return it }
                }
                findMatchingLrcInDirectory(parent, keys)?.let { matched ->
                    readTextFileSafely(matched)?.let { parse(it, matched.name) }?.let { return it }
                }
            }
        }

        // 3. SaveBox Lyrics, Music, Downloads, Favorites directories
        val saveBoxRoot = storage.getSaveBoxRootDir()
        listOf("Lyrics", "Music", "Downloads", "Favorites").forEach { folder ->
            val dir = File(saveBoxRoot, folder)
            findMatchingLrcInDirectory(dir, keys)?.let { matched ->
                readTextFileSafely(matched)?.let { parse(it, matched.name) }?.let { return it }
            }
        }

        // 4. Persisted SAF trees (if user linked Music / SD Card folder)
        runCatching {
            val perms = context.contentResolver.persistedUriPermissions
            perms.filter { it.isReadPermission }.forEach { perm ->
                val docRoot = DocumentFile.fromTreeUri(context, perm.uri) ?: return@forEach
                val matchedDoc = findMatchingLrcInSafTree(docRoot, keys, maxDepth = 2)
                if (matchedDoc != null) {
                    readUriTextSafely(context, matchedDoc.uri)?.let { text ->
                        parse(text, matchedDoc.name ?: ".lrc")
                    }?.let { return it }
                }
            }
        }

        // 5. MediaStore.Files lookup for .lrc matching track title/filename
        queryMediaStoreLrc(context, keys)?.let { return it }

        return null
    }

    fun saveImportedLrcForTrack(context: Context, track: DownloadEntity, uri: Uri): ParsedLyrics? {
        val raw = readUriTextSafely(context, uri) ?: return null
        val parsed = parse(raw, ".lrc") ?: return null
        val lyricsDir = StorageManager(context).getLyricsDir()
        val outFile = File(lyricsDir, "track_${track.id}.lrc")
        runCatching {
            outFile.writeText(raw, Charsets.UTF_8)
        }
        return parsed
    }

    private fun findMatchingLrcInDirectory(dir: File, keys: Set<String>): File? {
        if (!dir.exists() || !dir.isDirectory) return null
        val lrcFiles = dir.listFiles()?.filter { it.isFile && it.extension.equals("lrc", ignoreCase = true) }
            ?: return null
        return lrcFiles.firstOrNull { file ->
            normalizeMatchKey(file.nameWithoutExtension) in keys
        }
    }

    private fun findMatchingLrcInSafTree(
        dir: DocumentFile,
        keys: Set<String>,
        maxDepth: Int
    ): DocumentFile? {
        if (maxDepth < 0 || !dir.canRead()) return null
        val children = dir.listFiles()
        children.firstOrNull { doc ->
            doc.isFile &&
                (doc.name?.endsWith(".lrc", ignoreCase = true) == true) &&
                normalizeMatchKey(doc.name ?: "") in keys
        }?.let { return it }

        if (maxDepth > 0) {
            children.filter { it.isDirectory && !(it.name ?: "").startsWith(".") }.take(15).forEach { sub ->
                findMatchingLrcInSafTree(sub, keys, maxDepth - 1)?.let { return it }
            }
        }
        return null
    }

    private fun queryMediaStoreLrc(context: Context, keys: Set<String>): ParsedLyrics? {
        if (keys.isEmpty()) return null
        return runCatching {
            val uri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME
            )
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%.lrc")
            context.contentResolver.query(uri, projection, selection, args, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    if (normalizeMatchKey(name) in keys) {
                        val contentUri = ContentUris.withAppendedId(uri, cursor.getLong(idCol))
                        val text = readUriTextSafely(context, contentUri) ?: continue
                        parse(text, name)?.let { return@runCatching it }
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun readTextFileSafely(file: File): String? {
        return runCatching {
            val bytes = file.readBytes()
            decodeLyricsBytes(bytes)
        }.getOrNull()
    }

    private fun readUriTextSafely(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                decodeLyricsBytes(stream.readBytes())
            }
        }.getOrNull()
    }

    private fun decodeLyricsBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, Charsets.UTF_16BE)
            }
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            String(bytes, Charset.forName("ISO-8859-1"))
        } else {
            utf8
        }
    }
}
