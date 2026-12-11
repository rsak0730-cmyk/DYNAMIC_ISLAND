package com.ios27.island.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.ios27.island.data.CallActionKind
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem
import com.ios27.island.data.NotificationAction
import com.ios27.island.data.TransientIslandAlert
import com.ios27.island.sound.IslandSoundEngine
import java.util.concurrent.ConcurrentHashMap

/** Reads notification and media-session events without cancelling or mutating source notifications. */
class IslandNotificationService : NotificationListenerService() {
    companion object {
        private const val TAG = "IslandNotification"
        private const val NOTIFICATION_LIFETIME_MS = 8_000L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val controllers = ConcurrentHashMap<String, MediaController>()
    private val controllerCallbacks = ConcurrentHashMap<String, MediaController.Callback>()
    private val fallbackStopDebounces = ConcurrentHashMap<String, Runnable>()
    @Volatile private var activeFallbackPackages: Set<String> = emptySet()
    private var mediaSessionManager: MediaSessionManager? = null
    private var audioManager: AudioManager? = null
    private var sessionListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var audioCallbackRegistered = false

    private val activeSessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
        replaceSessionControllers(sessions.orEmpty())
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            refreshFallbackAudio(configs.orEmpty())
        }
    }

    override fun onCreate() {
        super.onCreate()
        IslandConfigStore.init(applicationContext)
        IslandSoundEngine.initialize(applicationContext)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        IslandStateBus.onMediaCommand = ::performMediaCommand
        IslandStateBus.onPauseAllMedia = ::pauseAllMedia
        IslandStateBus.onNotificationAction = ::performNotificationAction
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching {
            mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            val listener = activeSessionsListener
            sessionListener = listener
            mediaSessionManager?.addOnActiveSessionsChangedListener(
                listener,
                ComponentName(this, IslandNotificationService::class.java),
                mainHandler
            )
            replaceSessionControllers(mediaSessionManager?.getActiveSessions(ComponentName(this, IslandNotificationService::class.java)).orEmpty())
        }.onFailure { Log.i(TAG, "Media session access not enabled yet", it) }
        runCatching {
            audioManager?.registerAudioPlaybackCallback(playbackCallback, mainHandler)
            audioCallbackRegistered = true
            refreshFallbackAudio(audioManager?.activePlaybackConfigurations.orEmpty())
        }.onFailure { Log.w(TAG, "Audio playback observer unavailable", it) }
    }

    override fun onListenerDisconnected() {
        unregisterObservers()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val cfg = IslandConfigStore.config.value
        if (sbn.packageName == packageName || sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val notification = sbn.notification ?: return
        val profile = cfg.appDeepProfiles.firstOrNull { it.packageName == sbn.packageName }
        val earlyTitle = textExtra(notification, Notification.EXTRA_TITLE).orEmpty()
        val earlyBody = listOfNotNull(textExtra(notification, Notification.EXTRA_TEXT), textExtra(notification, Notification.EXTRA_BIG_TEXT), notification.tickerText?.toString()).joinToString(" ")
        val searchable = "$earlyTitle $earlyBody"
        val blocked = cfg.blockedKeywordsCsv.split(',').map(String::trim).filter(String::isNotEmpty)
        if (blocked.any { searchable.contains(it, ignoreCase = true) }) return
        if (profile?.notificationPolicy == com.ios27.island.data.AppNotifPolicy.BLOCK_FROM_ISLAND) return
        val priorityMatch = cfg.priorityKeywordsCsv.split(',').map(String::trim).filter(String::isNotEmpty).any { searchable.contains(it, ignoreCase = true) }
        val isCall = notification.category == Notification.CATEGORY_CALL
        if (isCall) {
            if (!cfg.enableCallModule) return
            val callId = "call:${sbn.key}"
            val actions = notification.actions.orEmpty().mapNotNull { action ->
                val title = action.title?.toString()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val pendingIntent = action.actionIntent ?: return@mapNotNull null
                NotificationAction(title, pendingIntent, classifyCallAction(title))
            }
            val ongoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
            val title = textExtra(notification, Notification.EXTRA_TITLE) ?: "Call"
            val detail = textExtra(notification, Notification.EXTRA_TEXT)
                ?: textExtra(notification, Notification.EXTRA_BIG_TEXT).orEmpty()
            IslandStateBus.putPersistentActivity(
                LiveActivityItem.Call(
                    id = callId,
                    packageName = sbn.packageName,
                    title = title,
                    detail = detail,
                    isOngoing = ongoing,
                    actions = actions,
                    notificationKey = sbn.key,
                    contentIntent = notification.contentIntent
                )
            )
            if (profile?.notificationPolicy == com.ios27.island.data.AppNotifPolicy.IMMEDIATE_EXPAND) IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
            else if (IslandStateBus.state.value.mode != IslandMode.EXPANDED) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
            return
        }
        val extras = notification.extras
        val progressMax = extras?.getInt(Notification.EXTRA_PROGRESS_MAX, 0) ?: 0
        val progressValue = extras?.getInt(Notification.EXTRA_PROGRESS, 0) ?: 0
        val rawTitle = textExtra(notification, Notification.EXTRA_TITLE).orEmpty()
        val rawText = listOfNotNull(textExtra(notification, Notification.EXTRA_TEXT), textExtra(notification, Notification.EXTRA_BIG_TEXT)).joinToString(" ")
        val parsedIntent = if (cfg.atomicIntentPillsEnabled) AtomicIntentParser.parse(sbn.packageName, rawTitle, rawText) else null
        if (parsedIntent != null) {
            val scoreId = "sports:${sbn.packageName}"
            val id = if (parsedIntent.kind == com.ios27.island.data.AtomicIntentKind.SPORTS) scoreId else "atomic:${sbn.key}"
            IslandStateBus.putPersistentActivity(LiveActivityItem.AtomicIntent(id, sbn.packageName, parsedIntent.title, parsedIntent.detail, parsedIntent.sideText, parsedIntent.kind))
            if (profile?.notificationPolicy == com.ios27.island.data.AppNotifPolicy.IMMEDIATE_EXPAND) IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
            else if (IslandStateBus.state.value.mode != IslandMode.EXPANDED) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
            return
        }
        if (cfg.enableDownloadProgress && notification.flags and Notification.FLAG_ONGOING_EVENT != 0 && progressMax > 0) {
            val percent = (progressValue * 100 / progressMax).coerceIn(0, 100)
            IslandStateBus.putPersistentActivity(LiveActivityItem.Transfer(
                id = "transfer:${sbn.key}", packageName = sbn.packageName,
                title = rawTitle.ifBlank { appLabel(sbn.packageName) }, detail = rawText.ifBlank { "$percent%" },
                progress = percent / 100f
            ))
            if (profile?.notificationPolicy == com.ios27.island.data.AppNotifPolicy.IMMEDIATE_EXPAND) IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
            else if (IslandStateBus.state.value.mode == IslandMode.IDLE) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
            return
        }
        if (cfg.enableProgressActivities && notification.flags and Notification.FLAG_ONGOING_EVENT != 0 && progressMax > 0) {
            val progressTitle = textExtra(notification, Notification.EXTRA_TITLE).orEmpty().ifBlank { appLabel(sbn.packageName) }
            IslandStateBus.putPersistentActivity(
                LiveActivityItem.Progress(
                    id = "progress:${sbn.key}",
                    packageName = sbn.packageName,
                    title = progressTitle,
                    detail = textExtra(notification, Notification.EXTRA_TEXT).orEmpty(),
                    progress = (progressValue.toFloat() / progressMax).coerceIn(0f, 1f)
                )
            )
            if (profile?.notificationPolicy == com.ios27.island.data.AppNotifPolicy.IMMEDIATE_EXPAND) IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
            else if (IslandStateBus.state.value.mode == IslandMode.IDLE) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
            return
        }
        val title = rawTitle.ifBlank { appLabel(sbn.packageName) }
        val message = rawText.ifBlank { notification.tickerText?.toString().orEmpty() }
        if (cfg.enableOtpPill) extractVerificationCode("$title $message")?.let { code ->
            val expires = android.os.SystemClock.elapsedRealtime() + NOTIFICATION_LIFETIME_MS
            IslandStateBus.putPersistentActivity(LiveActivityItem.VerificationCode("otp:${sbn.key}", sbn.packageName, code = code, expiresAtMillis = expires))
            if (profile?.notificationPolicy != com.ios27.island.data.AppNotifPolicy.SILENT_PILL_ONLY) IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.OTP_TELEGRAPH)
            if (profile?.notificationPolicy == com.ios27.island.data.AppNotifPolicy.IMMEDIATE_EXPAND) IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
            else if (IslandStateBus.state.value.mode != IslandMode.EXPANDED) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
            return
        }
        if (!cfg.enableNotificationsModule || notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val focusActive = IslandStateBus.state.value.focusLockEndsAtElapsedMillis > android.os.SystemClock.elapsedRealtime()
        val socialChat = listOf("whatsapp", "telegram", "instagram", "messenger", "discord", "snapchat", "signal", "slack", "teams", "wechat", "line").any { sbn.packageName.contains(it, ignoreCase = true) }
        if (focusActive && socialChat) return
        if (title.isBlank() && message.isBlank()) return
        val contentIntent = notification.contentIntent
        val alert = TransientIslandAlert(
            id = "notification:${sbn.key}",
            packageName = sbn.packageName,
            title = title,
            message = message,
            appLabel = appLabel(sbn.packageName),
            icon = notificationIcon(notification),
            contentIntent = contentIntent,
            expiresAtMillis = android.os.SystemClock.elapsedRealtime() + NOTIFICATION_LIFETIME_MS,
            priorityBoost = if (priorityMatch) 25 else 0,
            actions = notification.actions.orEmpty().mapNotNull { action ->
                val actionTitle = action.title?.toString()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val pendingIntent = action.actionIntent ?: return@mapNotNull null
                NotificationAction(actionTitle, pendingIntent)
            }
        )
        IslandStateBus.addNotification(alert)
        when (profile?.notificationPolicy) {
            com.ios27.island.data.AppNotifPolicy.IMMEDIATE_EXPAND -> IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
            com.ios27.island.data.AppNotifPolicy.SILENT_PILL_ONLY -> Unit
            else -> {
                if (priorityMatch) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
                maybeBriefExpand(sbn.packageName)
            }
        }
        if (profile?.notificationPolicy != com.ios27.island.data.AppNotifPolicy.SILENT_PILL_ONLY && profile?.suppressSoundEffects != true) {
            IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.NOTIFICATION)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        when {
            sbn.notification.category == Notification.CATEGORY_CALL -> IslandStateBus.removePersistentActivity("call:${sbn.key}")
            sbn.notification.flags and Notification.FLAG_ONGOING_EVENT != 0 -> {
                IslandStateBus.state.value.persistentActivities.filterIsInstance<LiveActivityItem.Transfer>().firstOrNull { it.id == "transfer:${sbn.key}" }?.takeIf { it.progress != null && it.progress >= 1f }?.let { IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.DOWNLOAD_COMPLETE) }
                IslandStateBus.removePersistentActivity("progress:${sbn.key}")
                IslandStateBus.removePersistentActivity("transfer:${sbn.key}")
            }
            else -> {
                IslandStateBus.removeNotification("notification:${sbn.key}")
                IslandStateBus.removePersistentActivity("atomic:${sbn.key}")
                IslandStateBus.removePersistentActivity("sports:${sbn.packageName}")
            }
        }
    }

    private fun extractVerificationCode(text: String): String? {
        if (!Regex("\\b(otp|verification|passcode|pin|code)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) return null
        return Regex("(?<!\\d)\\d{4,8}(?!\\d)").find(text)?.value
    }

    private fun maybeBriefExpand(packageName: String) {
        val configured = IslandConfigStore.config.value.appPillRules.any { rule ->
            rule.packageName == packageName && rule.behavior == com.ios27.island.data.AppPillBehavior.BRIEF_EXPAND_ON_CHANGE
        }
        if (!configured) return
        IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
        mainHandler.postDelayed({ if (IslandStateBus.state.value.mode == IslandMode.EXPANDED) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false) }, 1_500L)
    }

    private fun replaceSessionControllers(sessions: List<MediaController>) {
        val active = sessions.associateBy(::controllerKey)
        controllers.keys.toList().filterNot(active::containsKey).forEach { key ->
            controllers.remove(key)?.let { controller ->
                controllerCallbacks.remove(key)?.let { callback -> runCatching { controller.unregisterCallback(callback) } }
            }
        }
        active.forEach { (key, controller) ->
            if (controllers.put(key, controller) == null) {
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = publishController(controller)
                    override fun onPlaybackStateChanged(state: PlaybackState?) = publishController(controller)
                    override fun onSessionDestroyed() {
                        controllers.remove(key)
                        controllerCallbacks.remove(key)
                        publishBestMedia()
                    }
                }
                controllerCallbacks[key] = callback
                runCatching { controller.registerCallback(callback, mainHandler) }
            }
        }
        publishBestMedia()
    }

    private fun publishBestMedia() {
        val cfg = IslandConfigStore.config.value
        if (!cfg.enableMediaModule) {
            IslandStateBus.updateMedia(null)
            return
        }
        val candidates = controllers.values.mapNotNull(::toMediaItem)
        val chosen = candidates.maxWithOrNull(
            compareBy<LiveActivityItem.Media> { it.isPlaying }
                .thenBy { it.updatedAtMillis }
        )
        IslandStateBus.updateMedia(chosen)
        refreshFallbackAudio(audioManager?.activePlaybackConfigurations.orEmpty())
    }

    private fun publishController(controller: MediaController) {
        val candidate = toMediaItem(controller)
        if (candidate == null) {
            publishBestMedia()
            return
        }
        IslandStateBus.updateMedia(candidate)
        maybeBriefExpand(candidate.packageName)
        if (IslandStateBus.state.value.mode == IslandMode.IDLE) {
            IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
        }
        refreshFallbackAudio(audioManager?.activePlaybackConfigurations.orEmpty())
    }

    private fun toMediaItem(controller: MediaController): LiveActivityItem.Media? {
        val metadata = controller.metadata ?: return null
        val playback = controller.playbackState
        if (playback?.state == PlaybackState.STATE_NONE || playback?.state == PlaybackState.STATE_ERROR) return null
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: return null
        val packageName = controller.packageName
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)
        val position = playback?.position?.coerceAtLeast(0L) ?: 0L
        val art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val app = appLabel(packageName)
        return LiveActivityItem.Media(
            id = "media:$packageName",
            packageName = packageName,
            title = title,
            artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            albumArt = art,
            durationMillis = duration,
            positionMillis = position,
            lastUpdateTimeMs = playback?.lastPositionUpdateTime?.takeIf { it > 0L } ?: android.os.SystemClock.elapsedRealtime(),
            playbackSpeed = playback?.playbackSpeed?.takeIf { it > 0f } ?: 1.0f,
            isPlaying = playback?.state == PlaybackState.STATE_PLAYING,
            canSeek = ((playback?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO) != 0L,
            appLabel = app
        )
    }

    private fun refreshFallbackAudio(configurations: List<AudioPlaybackConfiguration>) {
        val cfg = IslandConfigStore.config.value
        val sessionsByPackage = controllers.values.mapNotNull { controller ->
            val item = toMediaItem(controller)
            if (item != null && item.isPlaying) item.packageName else null
        }.toSet()
        val eligibleConfigurations = configurations.filter { configuration ->
            val attributes = configuration.audioAttributes
            attributes.usage == AudioAttributes.USAGE_MEDIA ||
                attributes.usage == AudioAttributes.USAGE_UNKNOWN ||
                attributes.contentType == AudioAttributes.CONTENT_TYPE_MUSIC ||
                attributes.contentType == AudioAttributes.CONTENT_TYPE_MOVIE
        }
        val activeUids: Set<Int> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            eligibleConfigurations.mapNotNull { configuration ->
                runCatching { configuration.javaClass.getMethod("getClientUid").invoke(configuration) as? Int }.getOrNull()
            }.toSet()
        } else emptySet()
        val packagesFromUids = activeUids.flatMap { uid -> packageManager.getPackagesForUid(uid)?.toList().orEmpty() }
            .filterNot { it == packageName || it in sessionsByPackage }
        val audioActiveWithoutSession = sessionsByPackage.isEmpty() && (
            eligibleConfigurations.isNotEmpty() || runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)
        )
        val foreground = IslandStateBus.state.value.foregroundApp
        val foregroundPackage = foreground?.packageName?.takeIf { pkg ->
            audioActiveWithoutSession && pkg != packageName && pkg !in sessionsByPackage
        }
        val activePackageNames = if (!cfg.enableMediaModule) emptySet() else (packagesFromUids + listOfNotNull(foregroundPackage)).toSet()
        activeFallbackPackages = activePackageNames
        val activeFallbacks = activePackageNames.associateWith { pkg ->
            val foregroundInfo = foreground?.takeIf { it.packageName == pkg }
            LiveActivityItem.AudioFallback(
                id = "audio:$pkg",
                packageName = pkg,
                appLabel = foregroundInfo?.label?.takeIf(String::isNotBlank) ?: appLabel(pkg),
                appIcon = foregroundInfo?.icon ?: appIcon(pkg)
            )
        }
        val currentFallbacks = IslandStateBus.state.value.persistentActivities.filterIsInstance<LiveActivityItem.AudioFallback>()
        activeFallbacks.forEach { (pkg, item) ->
            fallbackStopDebounces.remove(pkg)?.let(mainHandler::removeCallbacks)
            IslandStateBus.putPersistentActivity(item)
        }
        currentFallbacks.filterNot { it.packageName in activePackageNames }.forEach { item ->
            if (!fallbackStopDebounces.containsKey(item.packageName)) {
                val stop = Runnable {
                    fallbackStopDebounces.remove(item.packageName)
                    if (item.packageName !in activeFallbackPackages) IslandStateBus.removePersistentActivity(item.id)
                }
                if (fallbackStopDebounces.putIfAbsent(item.packageName, stop) == null) mainHandler.postDelayed(stop, IslandConfigStore.config.value.reelsDebounceMs)
            }
        }
        if (activeFallbacks.isNotEmpty() && IslandStateBus.state.value.mode == IslandMode.IDLE) {
            IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
        }
    }

    private fun pauseAllMedia() {
        controllers.values.forEach { controller -> runCatching { controller.transportControls.pause() } }
    }

    private fun performMediaCommand(packageName: String, command: String, positionMillis: Long?) {
        val controller = controllers.values.firstOrNull { it.packageName == packageName } ?: return
        runCatching {
            val controls = controller.transportControls
            when (command) {
                "play" -> controls.play()
                "pause" -> controls.pause()
                "toggle" -> if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause() else controls.play()
                "next" -> controls.skipToNext()
                "previous" -> controls.skipToPrevious()
                "seek" -> positionMillis?.let(controls::seekTo)
            }
        }.onFailure { Log.w(TAG, "Media command failed", it) }
    }

    private fun performNotificationAction(id: String, pendingIntent: android.app.PendingIntent?) {
        runCatching { pendingIntent?.send() }.onFailure { Log.w(TAG, "Notification action failed", it) }
        if (IslandStateBus.state.value.persistentActivities.any { it is LiveActivityItem.Call && it.id == id }) {
            IslandStateBus.removePersistentActivity(id)
        } else {
            IslandStateBus.removeNotification(id)
        }
    }

    private fun unregisterObservers() {
        runCatching { sessionListener?.let { mediaSessionManager?.removeOnActiveSessionsChangedListener(it) } }
        sessionListener = null
        if (audioCallbackRegistered) runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
        audioCallbackRegistered = false
        controllers.forEach { (key, controller) ->
            controllerCallbacks[key]?.let { callback -> runCatching { controller.unregisterCallback(callback) } }
        }
        controllers.clear()
        controllerCallbacks.clear()
        fallbackStopDebounces.values.forEach(mainHandler::removeCallbacks)
        fallbackStopDebounces.clear()
        activeFallbackPackages = emptySet()
    }

    override fun onDestroy() {
        unregisterObservers()
        if (IslandStateBus.onMediaCommand != null) IslandStateBus.onMediaCommand = null
        if (IslandStateBus.onNotificationAction != null) IslandStateBus.onNotificationAction = null
        super.onDestroy()
    }

    private fun controllerKey(controller: MediaController): String = "${controller.packageName}:${controller.sessionToken.hashCode()}"

    private fun classifyCallAction(label: String): CallActionKind {
        val normalized = label.lowercase(java.util.Locale.ROOT)
        return when {
            listOf("answer", "accept", "pick up").any { normalized.contains(it) } -> CallActionKind.ACCEPT
            listOf("decline", "reject", "hang up", "end call").any { normalized.contains(it) } -> CallActionKind.DECLINE
            else -> CallActionKind.OTHER
        }
    }

    private fun textExtra(notification: Notification, key: String): String? =
        notification.extras?.getCharSequence(key)?.toString()?.takeIf(String::isNotBlank)

    private fun appLabel(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))

    private fun appIcon(pkg: String): Bitmap? = runCatching {
        drawableToBitmap(packageManager.getApplicationIcon(pkg))
    }.getOrNull()

    private fun notificationIcon(notification: Notification): Bitmap? = runCatching {
        val large = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) notification.getLargeIcon() else null
        large?.loadDrawable(this)?.let(::drawableToBitmap)
    }.getOrNull()

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable) drawable.bitmap?.let { return it }
        val width = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(256)
        val height = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(256)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
        }
    }
}
