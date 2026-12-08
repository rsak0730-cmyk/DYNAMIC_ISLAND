package com.ios27.island.stash

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val DEFAULT_EXPIRY_MS = 10 * 60 * 1000L
private const val MAX_CACHE_BYTES = 512L * 1024L * 1024L

enum class StashItemKind { IMAGE, VIDEO, DOCUMENT, APK, LINK, TEXT, OTHER }

data class StashedItem(
    val id: String,
    val kind: StashItemKind,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentUri: String?,
    val text: String?,
    val cachedFilePath: String?,
    val expiresAtMillis: Long,
    val thumbnail: Bitmap? = null
) {
    fun remainingFraction(nowMillis: Long = System.currentTimeMillis(), expiryDurationMillis: Long = DEFAULT_EXPIRY_MS): Float =
        ((expiresAtMillis - nowMillis).toFloat() / expiryDurationMillis.coerceAtLeast(1)).coerceIn(0f, 1f)
}

/** Thread-safe six-item cache. Local files are copied before exposing a durable FileProvider URI. */
class IslandStashRepository private constructor(private val context: Context) {
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheDirectory = File(context.cacheDir, "stash_cache").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("island_stash", Context.MODE_PRIVATE)
    private val _items = MutableStateFlow(loadIndex())
    val items = _items.asStateFlow()
    private var expiryJob: Job? = null

    init { startExpiryLoop() }

    suspend fun stashUri(source: Uri, expiryMillis: Long = DEFAULT_EXPIRY_MS): StashedItem = withContext(Dispatchers.IO) {
        val metadata = readMetadata(source)
        require(metadata.size <= MAX_CACHE_BYTES) { "File exceeds the 512 MiB stash limit" }
        val file = File(cacheDirectory, safeName(UUID.randomUUID().toString(), metadata.name))
        try {
            context.contentResolver.openInputStream(source).use { input ->
                requireNotNull(input) { "Could not open dropped content" }
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_CACHE_BYTES) { "File exceeds the 512 MiB stash limit" }
                        output.write(buffer, 0, read)
                    }
                }
            }
            val mime = metadata.mime.ifBlank { "application/octet-stream" }
            val localUri = FileProvider.getUriForFile(context, "${context.packageName}.stashprovider", file)
            val item = StashedItem(
                id = UUID.randomUUID().toString(), kind = kindFor(mime, metadata.name), displayName = metadata.name,
                mimeType = mime, sizeBytes = file.length(), contentUri = localUri.toString(), text = null,
                cachedFilePath = file.absolutePath, expiresAtMillis = System.currentTimeMillis() + expiryMillis.coerceAtLeast(1),
                thumbnail = imageThumbnail(file, mime)
            )
            insert(item)
            item
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
    }

    suspend fun stashText(value: String, expiryMillis: Long = DEFAULT_EXPIRY_MS): StashedItem {
        val clean = if (value.startsWith("http://", true) || value.startsWith("https://", true)) StashLinkCleaner.clean(value) else value
        require(clean.isNotBlank()) { "Text item cannot be empty" }
        val kind = if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) StashItemKind.LINK else StashItemKind.TEXT
        val item = StashedItem(UUID.randomUUID().toString(), kind, if (kind == StashItemKind.LINK) clean else "Text snippet", "text/plain", clean.toByteArray().size.toLong(), null, clean, null, System.currentTimeMillis() + expiryMillis.coerceAtLeast(1))
        insert(item)
        return item
    }

    suspend fun remove(id: String) = mutex.withLock {
        val removed = _items.value.firstOrNull { it.id == id } ?: return@withLock
        _items.value = _items.value.filterNot { it.id == id }
        deleteFile(removed)
        saveIndex()
    }

    suspend fun clearAll() = mutex.withLock {
        _items.value.forEach(::deleteFile)
        _items.value = emptyList()
        cacheDirectory.listFiles()?.forEach(File::delete)
        saveIndex()
    }

    private suspend fun insert(item: StashedItem) = mutex.withLock {
        val remaining = StashCapacityPolicy.keepNewestSix(_items.value + item)
        val retained = remaining.map { it.id }.toSet()
        _items.value.filterNot { it.id in retained }.forEach(::deleteFile)
        _items.value = remaining
        saveIndex()
    }

    private fun startExpiryLoop() {
        expiryJob?.cancel()
        expiryJob = scope.launch {
            while (true) {
                delay(1_000)
                val now = System.currentTimeMillis()
                mutex.withLock {
                    val (expired, live) = _items.value.partition { it.expiresAtMillis <= now }
                    if (expired.isNotEmpty()) {
                        expired.forEach(::deleteFile)
                        _items.value = live
                        saveIndex()
                    }
                }
            }
        }
    }

    private fun readMetadata(uri: Uri): Metadata {
        var name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Shared file"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) name = cursor.getString(nameIndex)?.takeIf(String::isNotBlank) ?: name
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex).coerceAtLeast(0)
                }
            }
        }
        return Metadata(name, context.contentResolver.getType(uri).orEmpty(), size)
    }

    private fun imageThumbnail(file: File, mime: String): Bitmap? {
        if (!mime.startsWith("image/")) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun loadIndex(): List<StashedItem> {
        val array = runCatching { JSONArray(prefs.getString("items", "[]")) }.getOrNull() ?: return emptyList()
        val now = System.currentTimeMillis()
        return (0 until array.length()).mapNotNull { index ->
            runCatching {
                val obj = array.getJSONObject(index)
                val path = obj.optString("path").takeIf(String::isNotBlank)
                val file = path?.let(::File)
                val expires = obj.optLong("expires")
                if (expires <= now || (path != null && file?.isFile != true)) return@runCatching null
                StashedItem(
                    id = obj.getString("id"), kind = StashItemKind.valueOf(obj.getString("kind")),
                    displayName = obj.getString("name"), mimeType = obj.optString("mime", "application/octet-stream"),
                    sizeBytes = obj.optLong("size"), contentUri = path?.let { FileProvider.getUriForFile(context, "${context.packageName}.stashprovider", File(it)).toString() },
                    text = obj.optString("text").takeIf(String::isNotBlank), cachedFilePath = path, expiresAtMillis = expires,
                    thumbnail = file?.let { imageThumbnail(it, obj.optString("mime")) }
                )
            }.getOrNull()
        }.takeLast(6)
    }

    private fun saveIndex() {
        val array = JSONArray()
        _items.value.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("kind", item.kind.name).put("name", item.displayName)
                .put("mime", item.mimeType).put("size", item.sizeBytes).put("path", item.cachedFilePath)
                .put("text", item.text).put("expires", item.expiresAtMillis))
        }
        prefs.edit().putString("items", array.toString()).apply()
    }

    private fun deleteFile(item: StashedItem) { item.cachedFilePath?.let { runCatching { File(it).delete() } } }
    private fun safeName(id: String, original: String): String {
        val cleaned = original.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80).ifBlank { "file" }
        return "${id}_$cleaned"
    }
    private fun kindFor(mime: String, name: String): StashItemKind = when {
        mime.startsWith("image/") -> StashItemKind.IMAGE
        mime.startsWith("video/") -> StashItemKind.VIDEO
        mime == "application/vnd.android.package-archive" || name.endsWith(".apk", true) -> StashItemKind.APK
        mime == "application/pdf" || mime.startsWith("text/") || mime.startsWith("application/") -> StashItemKind.DOCUMENT
        else -> StashItemKind.OTHER
    }

    private data class Metadata(val name: String, val mime: String, val size: Long)

    companion object {
        @Volatile private var instance: IslandStashRepository? = null
        fun get(context: Context): IslandStashRepository = instance ?: synchronized(this) {
            instance ?: IslandStashRepository(context.applicationContext).also { instance = it }
        }
        fun releaseForTests() { instance?.scope?.cancel(); instance = null }
    }
}

/** Removes common share-tracking parameters while preserving all other raw query fields. */
object StashCapacityPolicy {
    fun <T> keepNewestSix(items: List<T>): List<T> = items.takeLast(6)
}

object StashLinkCleaner {
    private val stripped = setOf("si", "igsh", "igshid")
    fun clean(value: String): String {
        val input = value.trim()
        val question = input.indexOf('?')
        if (question < 0) return input
        val hash = input.indexOf('#', question).let { if (it < 0) input.length else it }
        val query = input.substring(question + 1, hash)
        val kept = query.split('&').filter { part ->
            val key = part.substringBefore('=').replace('+', ' ').let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            val lower = key.lowercase()
            lower !in stripped && !lower.startsWith("utm_")
        }
        val prefix = input.substring(0, question)
        val fragment = input.substring(hash)
        return if (kept.isEmpty()) prefix + fragment else prefix + "?" + kept.joinToString("&") + fragment
    }
}
