package com.ios27.island.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.app.NotificationManager
import com.ios27.island.R
import com.ios27.island.data.IslandConfigStore

/** Short UI tones. SoundPool is used without requesting or changing audio focus. */
object IslandSoundEngine {
    enum class Effect { OPEN, CLOSE, NOTIFICATION, CHARGE_CONNECT, CHARGE_DISCONNECT, SYSTEM_EVENT, GESTURE }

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
        soundIds[Effect.OPEN] = pool.load(appContext, R.raw.island_open, 1)
        soundIds[Effect.CLOSE] = pool.load(appContext, R.raw.island_close, 1)
        soundIds[Effect.NOTIFICATION] = pool.load(appContext, R.raw.island_notification, 1)
        soundIds[Effect.CHARGE_CONNECT] = pool.load(appContext, R.raw.island_charge_connect, 1)
        soundIds[Effect.CHARGE_DISCONNECT] = pool.load(appContext, R.raw.island_charge_disconnect, 1)
        soundIds[Effect.SYSTEM_EVENT] = pool.load(appContext, R.raw.island_system_event, 1)
        soundIds[Effect.GESTURE] = pool.load(appContext, R.raw.island_gesture, 1)
        initialized = true
    }

    @Synchronized
    fun play(context: Context, effect: Effect) {
        val cfg = IslandConfigStore.config.value
        if (!cfg.soundEffectsEnabled || !isEffectEnabled(effect, cfg)) return
        playTone(context, effect)
    }

    @Synchronized
    fun playPreview(context: Context) {
        playTone(context, Effect.GESTURE)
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
        Effect.OPEN, Effect.CLOSE -> cfg.soundOnOpenClose
        Effect.NOTIFICATION -> cfg.soundOnNotifications
        Effect.CHARGE_CONNECT, Effect.CHARGE_DISCONNECT -> cfg.soundOnCharging
        Effect.SYSTEM_EVENT, Effect.GESTURE -> cfg.soundOnSystemEvents
    }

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
