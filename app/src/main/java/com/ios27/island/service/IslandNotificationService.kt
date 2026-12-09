package com.ios27.island.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.asImageBitmap
import com.ios27.island.data.CallActivity
import com.ios27.island.data.CallPhase
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.MediaActivity
import com.ios27.island.data.MediaTransportCallbacks
import com.ios27.island.data.NavigationActivity
import com.ios27.island.data.NotificationActionChip
import com.ios27.island.data.NotificationBanner
import com.ios27.island.data.OtpActivity
import com.ios27.island.data.TimerActivity
import com.ios27.island.data.TransferActivity

class IslandNotificationService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null

    private val otpKeywordRegex = Regex(
        pattern = "\\b(otp|code|verification|verify|pin|passcode|login|auth)\\b",
        option = RegexOption.IGNORE_CASE
    )
    private val otpDigitsRegex = Regex("\\b\\d{4,6}\\b")

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindPrimaryMediaController(controllers)
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushMediaState(activeController)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushMediaState(activeController)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        val component = ComponentName(this, IslandNotificationService::class.java)
        try {
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionListener, component)
            bindPrimaryMediaController(mediaSessionManager?.getActiveSessions(component))
        } catch (_: SecurityException) {
        }
    }

    override fun onListenerDisconnected() {
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
            activeController?.unregisterCallback(mediaCallback)
        } catch (_: Exception) {
        }
        activeController = null
        IslandStateBus.mediaTransport = MediaTransportCallbacks()
        super.onListenerDisconnected()
    }

    private fun bindPrimaryMediaController(controllers: List<MediaController>?) {
        val chosen = controllers?.firstOrNull {
            val st = it.playbackState?.state
            st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        } ?: controllers?.firstOrNull()

        if (chosen?.sessionToken != activeController?.sessionToken) {
            activeController?.unregisterCallback(mediaCallback)
            activeController = chosen
            activeController?.registerCallback(mediaCallback)
        }

        if (chosen != null) {
            IslandStateBus.mediaTransport = MediaTransportCallbacks(
                onPlayPause = {
                    val st = chosen.playbackState?.state
                    if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) {
                        chosen.transportControls.pause()
                    } else {
                        chosen.transportControls.play()
                    }
                },
                onNext = { chosen.transportControls.skipToNext() },
                onPrevious = { chosen.transportControls.skipToPrevious() },
                onSeekTo = { posMs -> chosen.transportControls.seekTo(posMs) }
            )
        } else {
            IslandStateBus.mediaTransport = MediaTransportCallbacks()
        }

        pushMediaState(activeController)
    }

    private fun pushMediaState(controller: MediaController?) {
        if (controller == null) {
            if (IslandStateBus.state.value.media?.isInAppAudioOnly == false) {
                IslandStateBus.updateMedia(null)
            }
            return
        }

        val pbState = controller.playbackState
        val state = pbState?.state ?: PlaybackState.STATE_NONE
        val isPlaying = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: IslandStateBus.getOrLoadAppVisual(this, controller.packageName).appLabel
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val artBitmap = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val duration = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val position = (pbState?.position ?: 0L).coerceAtLeast(0L)
        val speed = pbState?.playbackSpeed ?: 1.0f
        val updatedAt = pbState?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()

        IslandStateBus.updateMedia(
            MediaActivity(
                packageName = controller.packageName,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                isInAppAudioOnly = false,
                albumArt = artBitmap?.asImageBitmap(),
                durationMs = duration,
                positionMs = position,
                playbackSpeed = speed,
                updatedAtElapsedMs = updatedAt
            )
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return
        if (pkg in IslandConfig.settings.value.mutedPackages) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val fullBody = bigText.ifEmpty { text }

        // 1. Google Maps Turn-by-Turn Navigation Pill
        if (IslandConfig.settings.value.mapsNavigationPill &&
            pkg == "com.google.android.apps.maps" &&
            (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0 &&
            (title.isNotEmpty() || fullBody.isNotEmpty())
        ) {
            IslandStateBus.updateNavigation(
                NavigationActivity(
                    key = sbn.key,
                    packageName = pkg,
                    distanceText = title.ifEmpty { "Maps" },
                    instructionText = fullBody.ifEmpty { "Navigating" }
                )
            )
            return
        }

        // 2. VoIP / Telecom Call Notifications
        if (notification.category == Notification.CATEGORY_CALL) {
            val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
            IslandStateBus.updateCall(
                CallActivity(
                    phase = if (isOngoing) CallPhase.ACTIVE else CallPhase.RINGING,
                    callerName = title.ifEmpty { "Incoming Call" },
                    packageName = pkg,
                    connectedAtElapsedMs = System.currentTimeMillis(),
                    isVoip = true
                )
            )
            return
        }

        // 3. Smart OTP Auto-Grabber
        if (IslandConfig.settings.value.smartOtpGrabber && fullBody.isNotEmpty()) {
            val combined = "$title $fullBody"
            if (otpKeywordRegex.containsMatchIn(combined)) {
                val otpCode = otpDigitsRegex.find(fullBody)?.value
                    ?: otpDigitsRegex.find(title)?.value
                if (!otpCode.isNullOrEmpty()) {
                    val senderLabel = title.ifEmpty {
                        IslandStateBus.getOrLoadAppVisual(this, pkg).appLabel
                    }
                    IslandStateBus.triggerOtp(
                        OtpActivity(
                            code = otpCode,
                            sender = senderLabel,
                            packageName = pkg
                        )
                    )
                    return
                }
            }
        }

        // 4. Live File Transfers & Downloads via Progress Extras
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val progress = extras.getInt(Notification.EXTRA_PROGRESS, -1)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        if ((max > 0 && progress >= 0) || indeterminate) {
            val done = !indeterminate && max > 0 && progress >= max
            IslandStateBus.updateTransfer(
                TransferActivity(
                    key = sbn.key,
                    packageName = pkg,
                    title = title.ifEmpty { "Transferring" },
                    progress = progress.coerceAtLeast(0),
                    maxProgress = max.coerceAtLeast(1),
                    indeterminate = indeterminate,
                    completed = done
                )
            )
            if (done) {
                mainHandler.postDelayed({
                    if (IslandStateBus.state.value.transfer?.key == sbn.key) {
                        IslandStateBus.updateTransfer(null)
                    }
                }, 2000L)
            }
            return
        }

        // 5. Live Timers, Stopwatches & Voice / Screen Recordings
        val showChrono = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val isCountdown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
        if ((showChrono || notification.category == Notification.CATEGORY_ALARM) && notification.`when` > 0L) {
            IslandStateBus.updateTimer(
                TimerActivity(
                    key = sbn.key,
                    packageName = pkg,
                    label = title.ifEmpty { if (isCountdown) "Timer" else "Recording" },
                    baseWhenEpochMs = notification.`when`,
                    isCountdown = isCountdown
                )
            )
            return
        }

        // 6. Ignore ongoing media notifications
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if (title.isEmpty() && fullBody.isEmpty()) return

        // 7. Extract clickable Notification Actions
        val actionChips = notification.actions
            ?.mapNotNull { act ->
                val actTitle = act.title?.toString()?.trim().orEmpty()
                val pi = act.actionIntent
                if (actTitle.isNotEmpty() && pi != null) {
                    NotificationActionChip(label = actTitle, pendingIntent = pi)
                } else {
                    null
                }
            }
            ?.take(2)
            .orEmpty()

        IslandStateBus.showNotification(
            NotificationBanner(
                key = sbn.key,
                packageName = pkg,
                title = title,
                body = fullBody,
                actions = actionChips,
                contentIntent = notification.contentIntent
            )
        )
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = Runnable { IslandStateBus.dismissNotification(sbn.key) }
        mainHandler.postDelayed(dismissRunnable!!, IslandConfig.settings.value.notificationBannerMs)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        val current = IslandStateBus.state.value
        if (current.notification?.key == key) {
            IslandStateBus.dismissNotification(key)
        }
        if (current.navigation?.key == key) {
            IslandStateBus.updateNavigation(null)
        }
        if (current.transfer?.key == key) {
            IslandStateBus.updateTransfer(null)
        }
        if (current.timer?.key == key) {
            IslandStateBus.updateTimer(null)
        }
        if (sbn.notification?.category == Notification.CATEGORY_CALL && current.call.isVoip) {
            IslandStateBus.updateCall(CallActivity(phase = CallPhase.NONE))
        }
    }
}
