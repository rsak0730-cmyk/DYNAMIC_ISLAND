package com.ios27.island.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.app.NotificationManager
import com.ios27.island.data.IslandConfigStore

/** Short UI tones. SoundPool is used without requesting or changing audio focus. */
object IslandSoundEngine {
    enum class Effect { OPEN, CLOSE, NOTIFICATION, CHARGE_CONNECT, CHARGE_DISCONNECT, SYSTEM_EVENT, GESTURE, ISLAND_EXPAND, ISLAND_COLLAPSE, MULTIPLEX_SWIPE, NOTIFICATION_CHIME, OTP_TELEGRAPH, BLUETOOTH_DOCK, TIMER_COMPLETE, DOWNLOAD_COMPLETE, FOCUS_BELL, LOW_BATTERY_SONAR, RINGER_WOODBLOCK, STOPWATCH_LAP, SCREEN_TIME_NUDGE, VOICE_MEMO_START, VOICE_MEMO_STOP, ACTION_SHUTTER, ERROR_THUD }

    private var soundPool: SoundPool? = null
    private val soundIds = mutableMapOf<Effect, Int>()
    private val loadedSoundIds = mutableSetOf<Int>()
    private val pendingPlays = mutableMapOf<Int, Int>()
    private var initialized = false

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
        soundPool = pool
        pool.setOnLoadCompleteListener { loadedPool, sampleId, status ->
            synchronized(this) {
                if (status == 0) {
                    loadedSoundIds += sampleId
                    val queuedPlays = pendingPlays.remove(sampleId) ?: 0
                    repeat(queuedPlays.coerceAtMost(1)) {
                        runCatching { loadedPool.play(sampleId, 0.32f, 0.32f, 1, 0, 1f) }
                    }
                }
            }
        }
        Effect.entries.forEach { effect ->
            val path = IslandSoundSynth.writeWav(appContext.cacheDir, effect)
            soundIds[effect] = pool.load(path, 1)
        }
        initialized = true
    }

    @Synchronized
    fun play(context: Context, effect: Effect) {
        val cfg = IslandConfigStore.config.value
        if (!cfg.soundEffectsEnabled || !isEffectEnabled(effect, cfg) || (cfg.quietHoursEnabled && isQuietHours(cfg))) return
        val foregroundPackage = com.ios27.island.data.IslandStateBus.state.value.foregroundApp?.packageName
        if (cfg.appDeepProfiles.any { it.packageName == foregroundPackage && it.suppressSoundEffects }) return
        playTone(context, effect)
    }

    @Synchronized
    fun playPreview(context: Context) {
        playTone(context, Effect.GESTURE)
    }

    @Synchronized
    fun playPreviewEffect(context: Context, effect: Effect) {
        if (isQuietHours(IslandConfigStore.config.value)) return
        playTone(context, effect)
    }

    private fun playTone(context: Context, effect: Effect) {
        val appContext = context.applicationContext
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (notificationManager != null && runCatching {
                notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
            }.getOrDefault(true)
        ) return
        initialize(appContext)
        val id = soundIds[effect] ?: return
        if (id !in loadedSoundIds) {
            pendingPlays[id] = 1
            return
        }
        runCatching { soundPool?.play(id, 0.32f, 0.32f, 1, 0, 1f) }
    }

    private fun isEffectEnabled(effect: Effect, cfg: com.ios27.island.data.IslandConfig): Boolean = when (effect) {
        Effect.OPEN, Effect.CLOSE, Effect.ISLAND_EXPAND, Effect.ISLAND_COLLAPSE -> cfg.soundOnOpenClose
        Effect.NOTIFICATION, Effect.NOTIFICATION_CHIME, Effect.OTP_TELEGRAPH -> cfg.soundOnNotifications
        Effect.CHARGE_CONNECT, Effect.CHARGE_DISCONNECT -> cfg.soundOnCharging
        Effect.SYSTEM_EVENT, Effect.GESTURE, Effect.MULTIPLEX_SWIPE, Effect.BLUETOOTH_DOCK,
        Effect.TIMER_COMPLETE, Effect.DOWNLOAD_COMPLETE, Effect.FOCUS_BELL, Effect.LOW_BATTERY_SONAR,
        Effect.RINGER_WOODBLOCK, Effect.STOPWATCH_LAP, Effect.SCREEN_TIME_NUDGE,
        Effect.VOICE_MEMO_START, Effect.VOICE_MEMO_STOP, Effect.ACTION_SHUTTER, Effect.ERROR_THUD -> cfg.soundOnSystemEvents
    }

    private fun isQuietHours(cfg: com.ios27.island.data.IslandConfig): Boolean = runCatching {
        val now = java.time.LocalTime.now()
        val start = java.time.LocalTime.parse(cfg.quietHoursStart)
        val end = java.time.LocalTime.parse(cfg.quietHoursEnd)
        if (start <= end) now >= start && now < end else now >= start || now < end
    }.getOrDefault(false)

    @Synchronized
    fun release() {
        soundPool?.release()
        soundPool = null
        soundIds.clear()
        loadedSoundIds.clear()
        pendingPlays.clear()
        initialized = false
    }
}
