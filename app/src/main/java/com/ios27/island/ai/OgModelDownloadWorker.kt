package com.ios27.island.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OgModelDownloadWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val profile = inputData.getString(KEY_PROFILE)?.let { name ->
            runCatching { OgModelProfile.valueOf(name) }.getOrNull()
        } ?: return@withContext Result.failure()
        val finalFile = profile.fileIn(applicationContext.filesDir)
        if (finalFile.isFile && finalFile.length() == profile.expectedBytes && sha256(finalFile) == profile.sha256) {
            return@withContext Result.success()
        }
        val partial = File(applicationContext.filesDir, "${profile.fileName}.part")
        var connection: HttpURLConnection? = null
        try {
            setForeground(createForeground("Preparing ${profile.displayName}", 0))
            var received = partial.takeIf { it.isFile }?.length()?.coerceAtMost(profile.expectedBytes) ?: 0L
            connection = (URL(profile.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                if (received > 0L) setRequestProperty("Range", "bytes=$received-")
            }
            connection.connect()
            if (received > 0L && connection.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                partial.delete()
                received = 0L
                connection.disconnect()
                connection = (URL(profile.downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                }
                connection.connect()
            }
            if (connection.responseCode !in 200..299) return@withContext Result.retry()
            val advertisedLength = connection.getHeaderFieldLong("Content-Length", -1L)
            val remaining = profile.expectedBytes - received
            if (advertisedLength > 0L && advertisedLength != remaining) return@withContext Result.failure()
            val digest = MessageDigest.getInstance("SHA-256")
            if (received > 0L) partial.inputStream().buffered().use { existing ->
                val hashBuffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
                while (true) {
                    val n = existing.read(hashBuffer)
                    if (n < 0) break
                    digest.update(hashBuffer, 0, n)
                }
            }
            connection.inputStream.buffered().use { input ->
                FileOutputStream(partial, append = received > 0L).buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
                    while (true) {
                        if (isStopped) throw InterruptedException("Download cancelled")
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        received += count
                        setProgress(workDataOfProgress(received, profile.expectedBytes))
                        setForeground(createForeground("Downloading OG model", (received * 100 / profile.expectedBytes).toInt()))
                    }
                }
            }
            if (received != profile.expectedBytes || digest.digest().toHex() != profile.sha256) {
                partial.delete()
                return@withContext Result.failure()
            }
            if (!partial.renameTo(finalFile)) {
                partial.copyTo(finalFile, overwrite = true)
                partial.delete()
            }
            Result.success()
        } catch (cancelled: InterruptedException) {
            Result.failure()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: java.io.IOException) {
            Result.retry()
        } catch (_: Exception) {
            partial.delete()
            Result.failure()
        } finally {
            connection?.disconnect()
        }
    }

    private fun workDataOfProgress(bytes: Long, total: Long) = androidx.work.workDataOf(
        KEY_DOWNLOADED to bytes,
        KEY_TOTAL to total,
        KEY_PERCENT to (bytes * 100 / total).toInt()
    )

    private fun createForeground(text: String, progress: Int): ForegroundInfo {
        ensureChannel()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("OG Local AI")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress.coerceIn(0, 100), false)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "OG model download", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun sha256(file: File): String = file.inputStream().buffered().use { stream ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 16)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
        digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        const val KEY_PROFILE = "profile"
        const val KEY_DOWNLOADED = "downloaded_bytes"
        const val KEY_TOTAL = "total_bytes"
        const val KEY_PERCENT = "percent"
        private const val CHANNEL_ID = "og_model_download"
        private const val NOTIFICATION_ID = 27501
    }
}
