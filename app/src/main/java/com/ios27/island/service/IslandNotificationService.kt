package com.ios27.island.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem

class IslandNotificationService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishMediaState()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishMediaState()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachTopMediaController(controllers)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        IslandConfigStore.init(applicationContext)
        setupMediaBridge()
        wireMediaTransportActions()
    }

    override fun onDestroy() {
        activeController?.unregisterCallback(mediaCallback)
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        super.onDestroy()
    }

    private fun setupMediaBridge() {
        runCatching {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = manager
            val component = ComponentName(this, IslandNotificationService::class.java)
            manager.addOnActiveSessionsChangedListener(sessionsListener, component)
            attachTopMediaController(manager.getActiveSessions(component))
        }
    }

    private fun attachTopMediaController(controllers: List<MediaController>?) {
        activeController?.unregisterCallback(mediaCallback)
        val top = controllers
            ?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers?.firstOrNull()
        activeController = top
        if (top != null) {
            top.registerCallback(mediaCallback)
            publishMediaState()
        } else {
            IslandStateBus.removeActivity("media")
            IslandStateBus.removeActivity("media_fallback")
        }
    }

    private fun publishMediaState() {
        if (!IslandConfigStore.config.value.enableMediaModule) return
        val controller = activeController ?: return
        val meta = controller.metadata
        val pb = controller.playbackState

        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
        if (title.isNullOrBlank()) {
            IslandStateBus.removeActivity("media")
            if (pb?.state == PlaybackState.STATE_PLAYING) {
                IslandStateBus.upsertActivity(
                    LiveActivityItem.AudioIndicator(packageName = controller.packageName),
                    autoShowCompact = true
                )
            } else {
                IslandStateBus.removeActivity("media_fallback")
            }
            return
        }
        IslandStateBus.removeActivity("media_fallback")

        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: "Now Playing"
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val duration = meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(1L)
        val position = (pb?.position ?: 0L).coerceAtLeast(0L)
        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING

        IslandStateBus.upsertActivity(
            LiveActivityItem.Media(
                packageName = controller.packageName,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                positionMs = position,
                durationMs = duration,
                lastPositionUpdateTimeMs = pb?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
                playbackSpeed = pb?.playbackSpeed ?: 0f,
                albumArt = art,
                dominantColor = sampleDominantColor(art),
                contentIntent = controller.sessionActivity
            ),
            autoShowCompact = isPlaying
        )
    }

    private fun wireMediaTransportActions() {
        IslandStateBus.onMediaPlayPause = {
            val ctrl = activeController
            if (ctrl != null) {
                if (ctrl.playbackState?.state == PlaybackState.STATE_PLAYING) {
                    ctrl.transportControls.pause()
                } else {
                    ctrl.transportControls.play()
                }
            } else {
                // Toggle demo state if testing without active player
                val current = IslandStateBus.state.value.activities.filterIsInstance<LiveActivityItem.Media>().firstOrNull()
                if (current != null) {
                    IslandStateBus.upsertActivity(current.copy(isPlaying = !current.isPlaying))
                }
            }
        }
        IslandStateBus.onMediaNext = { activeController?.transportControls?.skipToNext() }
        IslandStateBus.onMediaPrev = { activeController?.transportControls?.skipToPrevious() }
        IslandStateBus.onMediaSeek = { pos -> activeController?.transportControls?.seekTo(pos) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotif = sbn ?: return
        if (statusBarNotif.packageName == packageName) return

        val cfg = IslandConfigStore.config.value
        val notif = statusBarNotif.notification ?: return
        val extras = notif.extras ?: return

        // Skip generic media notifications because MediaSessionManager handles them cleanly
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        val combinedText = "$title $text".trim()
        val codePattern = Regex("(?<!\\d)\\d{4,6}(?!\\d)")
        val otpKeyword = Regex("(?i)\\b(otp|one.?time|verification code|auth(?:entication)? code)\\b")
        if (otpKeyword.containsMatchIn(combinedText)) {
            val code = codePattern.find(combinedText)?.value
            if (code != null) {
                IslandStateBus.upsertActivity(
                    LiveActivityItem.OtpCode(
                        id = statusBarNotif.key,
                        packageName = statusBarNotif.packageName,
                        appName = getAppLabel(statusBarNotif.packageName),
                        code = code,
                        expiresAt = System.currentTimeMillis() + 5000L
                    )
                )
                return
            }
        }

        val provider = deliveryProvider(statusBarNotif.packageName)
        if (provider != null && combinedText.isNotBlank()) {
            val eta = Regex("(?i)(?:arriving\\s+in|arrives\\s+in|in)\\s+(\\d{1,2})\\s*(?:mins?|minutes?)").find(combinedText)
                ?.groupValues?.getOrNull(1)?.let { "$it min" }
            val normalized = combinedText.lowercase()
            val progress = when {
                "delivered" in normalized || "completed" in normalized -> 1f
                "picked up" in normalized || "picked-up" in normalized -> 0.58f
                "on the way" in normalized || "out for delivery" in normalized -> 0.76f
                else -> 0.35f
            }
            IslandStateBus.upsertActivity(
                LiveActivityItem.DeliveryTracker(
                    id = statusBarNotif.key,
                    packageName = statusBarNotif.packageName,
                    provider = provider,
                    status = text.ifBlank { title }.take(80),
                    etaText = eta,
                    progress = progress
                )
            )
            return
        }

        val isSportsPackage = statusBarNotif.packageName.contains("cric", true) ||
            statusBarNotif.packageName.contains("sport", true) || statusBarNotif.packageName.contains("espn", true)
        val hasScore = Regex("(?i)\\b[A-Z]{2,4}\\s+\\d{1,3}(?:/\\d{1,2})?\\s*[•|]?\\s*\\d{1,2}(?:\\.\\d)?\\s*(?:ov|overs)\\b").containsMatchIn(combinedText)
        if (isSportsPackage && hasScore) {
            IslandStateBus.upsertActivity(
                LiveActivityItem.SportsScore(
                    id = statusBarNotif.key,
                    packageName = statusBarNotif.packageName,
                    update = combinedText.take(100)
                )
            )
            return
        }

        val isOngoing = (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val mapsNavigation = statusBarNotif.packageName == "com.google.android.apps.maps" && isOngoing
        if (mapsNavigation && cfg.enableProgressActivities) {
            IslandStateBus.upsertActivity(
                LiveActivityItem.ProgressTask(
                    id = statusBarNotif.key,
                    packageName = statusBarNotif.packageName,
                    title = "Google Maps navigation",
                    subtitle = combinedText.take(120),
                    progress = 0f,
                    contentIntent = notif.contentIntent,
                    silenceExpiresAtMillis = System.currentTimeMillis() + 2_000L,
                    isIndeterminate = true
                )
            )
            return
        }
        val progress = extras.getInt(Notification.EXTRA_PROGRESS, -1)
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, -1)

        // 1. Live Progress / Timer / Delivery / Navigation Activity
        val hasProgressData = extras.containsKey(Notification.EXTRA_PROGRESS) ||
            extras.containsKey(Notification.EXTRA_PROGRESS_MAX)
        val indeterminateProgress = hasProgressData && progressMax <= 0
        if (cfg.enableProgressActivities && isOngoing && hasProgressData &&
            (indeterminateProgress || (progress >= 0 && progressMax > 0))
        ) {
            val fraction = if (indeterminateProgress) 0f else (progress.toFloat() / progressMax.toFloat()).coerceIn(0f, 1f)
            IslandStateBus.upsertActivity(
                LiveActivityItem.ProgressTask(
                    id = statusBarNotif.key,
                    packageName = statusBarNotif.packageName,
                    title = title.ifEmpty { getAppLabel(statusBarNotif.packageName) },
                    subtitle = text.ifEmpty { "${(fraction * 100).toInt()}%" },
                    progress = fraction,
                    contentIntent = notif.contentIntent,
                    silenceExpiresAtMillis = System.currentTimeMillis() + 2_000L,
                    isIndeterminate = indeterminateProgress
                )
            )
            return
        }

        // 2. Calls & Standard Notification Banners
        if (!cfg.enableNotificationsModule) return
        val isCall = notif.category == Notification.CATEGORY_CALL
        if (isOngoing && !isCall) return
        if (cfg.quietHoursEnabled && !isCall && isInQuietHours()) return

        val actions = notif.actions.orEmpty()
        val parsedCall = if (isCall) CallNotificationParser.parse(
            notif, getSystemService(Context.AUDIO_SERVICE) as AudioManager
        ) else null
        val displayTitle = parsedCall?.caller ?: title
        val displayMessage = parsedCall?.status ?: text
        val isNewBanner = IslandStateBus.state.value.activities.none { it.id == statusBarNotif.key }
        val appLabel = getAppLabel(statusBarNotif.packageName)
        val appIcon = getAppIconBitmap(statusBarNotif.packageName)

        IslandStateBus.upsertActivity(
            LiveActivityItem.NotificationBanner(
                id = statusBarNotif.key,
                packageName = statusBarNotif.packageName,
                appName = appLabel,
                title = displayTitle.ifEmpty { appLabel },
                message = displayMessage,
                icon = appIcon,
                contentIntent = notif.contentIntent,
                isCall = isCall,
                callOngoing = parsedCall?.ongoing == true,
                callStartedAtElapsed = parsedCall?.startedAtElapsed ?: 0L,
                actionLabels = actions.filter { it.actionIntent != null }.map { it.title?.toString().orEmpty() },
                actionIntents = actions.filter { it.actionIntent != null }.map { it.actionIntent },
                expiresAt = System.currentTimeMillis() + if (isCall) 30_000L else if (cfg.autoCollapseSeconds > 0f) (cfg.autoCollapseSeconds * 1000).toLong() else 5_000L
            )
        )
        if (isNewBanner && cfg.soundEffectsEnabled && cfg.soundOnNotifications) {
            runCatching { (getSystemService(Context.AUDIO_SERVICE) as AudioManager).playSoundEffect(AudioManager.FX_KEY_CLICK) }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let { IslandStateBus.removeActivity(it) }
    }

    private fun isInQuietHours(): Boolean {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return hour >= 22 || hour < 7
    }

    private fun deliveryProvider(pkg: String): String? = when {
        pkg == "com.application.zomato" -> "Zomato"
        pkg == "in.swiggy.android" -> "Swiggy"
        pkg == "com.grofers.customerapp" || pkg == "com.blinkit.app" -> "Blinkit"
        pkg == "com.ubercab" -> "Uber"
        pkg == "com.rapido.passenger" -> "Rapido"
        else -> null
    }

    private fun getAppLabel(pkg: String): String = runCatching {
        val info = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(pkg)

    private fun getAppIconBitmap(pkg: String): Bitmap? = runCatching {
        val drawable = packageManager.getApplicationIcon(pkg)
        drawableToBitmap(drawable, 72)
    }.getOrNull()

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) return drawable.bitmap
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    private fun sampleDominantColor(bitmap: Bitmap?): Long {
        if (bitmap == null || bitmap.width == 0 || bitmap.height == 0) return 0xFF38BDF8
        return runCatching {
            val scaled = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
            var r = 0L; var g = 0L; var b = 0L; var count = 0L
            for (x in 0 until 8) {
                for (y in 0 until 8) {
                    val px = scaled.getPixel(x, y)
                    val cr = (px shr 16) and 0xFF
                    val cg = (px shr 8) and 0xFF
                    val cb = px and 0xFF
                    if (cr + cg + cb > 90) { // Skip near-black pixels
                        r += cr; g += cg; b += cb; count++
                    }
                }
            }
            if (count == 0L) 0xFF38BDF8
            else (0xFF000000L or ((r / count) shl 16) or ((g / count) shl 8) or (b / count))
        }.getOrDefault(0xFF38BDF8)
    }
}
