package com.ios27.island.sound

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Audio
import androidx.core.content.ContextCompat
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** MediaStore-backed AAC voice memo recorder; audio files are created in Music/IslandNotes. */
object VoiceMemoRecorder {
    private var recorder: MediaRecorder? = null
    private var descriptor: android.os.ParcelFileDescriptor? = null
    private var outputUri: android.net.Uri? = null
    private var startedAt = 0L
    private var paused = false
    private var accumulatedPause = 0L
    private var pauseAt = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val active = recorder ?: return
            val elapsed = (android.os.SystemClock.elapsedRealtime() - startedAt - accumulatedPause - if (paused) android.os.SystemClock.elapsedRealtime() - pauseAt else 0L).coerceAtLeast(0L)
            IslandStateBus.putPersistentActivity(LiveActivityItem.VoiceRecording(elapsedMillis = elapsed, amplitude = runCatching { active.maxAmplitude }.getOrDefault(0), paused = paused))
            handler.postDelayed(this, 250L)
        }
    }

    @Synchronized
    fun start(context: Context): Boolean {
        if (recorder != null) return true
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IslandNote_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())}.m4a")
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.RELATIVE_PATH, "Music/IslandNotes")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        val fd = resolver.openFileDescriptor(uri, "w")
        if (fd == null) { resolver.delete(uri, null, null); return false }
        val audio = try { MediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44_100)
            setAudioEncodingBitRate(96_000)
            setOutputFile(fd.fileDescriptor)
            prepare()
            start()
        } } catch (_: Exception) {
            runCatching { fd.close() }
            resolver.delete(uri, null, null)
            return false
        }
        recorder = audio
        descriptor = fd
        outputUri = uri
        startedAt = android.os.SystemClock.elapsedRealtime()
        paused = false
        accumulatedPause = 0L
        handler.post(tick)
        IslandSoundEngine.play(context.applicationContext, IslandSoundEngine.Effect.VOICE_MEMO_START)
        return true
    }

    @Synchronized
    fun togglePause(): Boolean {
        val active = recorder ?: return false
        if (Build.VERSION.SDK_INT < 24) return false
        return try {
            if (paused) {
                active.resume()
                accumulatedPause += android.os.SystemClock.elapsedRealtime() - pauseAt
                paused = false
            } else {
                active.pause()
                paused = true
                pauseAt = android.os.SystemClock.elapsedRealtime()
            }
            true
        } catch (_: Exception) { false }
    }

    @Synchronized
    fun stop(context: Context): android.net.Uri? {
        val active = recorder ?: return null
        handler.removeCallbacks(tick)
        runCatching { active.stop() }
        runCatching { active.reset() }
        runCatching { active.release() }
        recorder = null
        runCatching { descriptor?.close() }
        descriptor = null
        val uri = outputUri
        outputUri = null
        if (uri != null && Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            runCatching { context.contentResolver.update(uri, values, null, null) }
        }
        IslandStateBus.removePersistentActivity("voice-memo-recording")
        IslandSoundEngine.play(context.applicationContext, IslandSoundEngine.Effect.VOICE_MEMO_STOP)
        return uri
    }

    @Synchronized
    fun isRecording(): Boolean = recorder != null
}
