package com.ios27.island.service

import android.app.Notification
import android.media.AudioManager

/** Shared parsing rules for notification-backed cellular and VoIP call cards. */
object CallNotificationParser {
    data class ParsedCall(val caller: String, val status: String, val ongoing: Boolean, val startedAtElapsed: Long)

    fun parse(notification: Notification, audioManager: AudioManager): ParsedCall {
        val extras = notification.extras
        val actions = notification.actions.orEmpty().mapNotNull { it.title?.toString()?.trim()?.lowercase() }
        val hasAnswerAction = actions.any { it.contains("answer") || it.contains("accept") }
        val hasActiveAction = actions.any { action ->
            listOf("hang up", "end call", "mute", "speaker").any(action::contains)
        }
        val chronometer = extras?.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) == true
        val inCallAudioMode = audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
        val ongoing = (hasActiveAction && !hasAnswerAction) || chronometer || inCallAudioMode

        // CallStyle notifications expose the actual contact as Person; EXTRA_TITLE often
        // contains generic state text such as "Ongoing call" and should not mask the caller.
        val caller = extras?.getParcelable<android.app.Person>(Notification.EXTRA_CALL_PERSON)?.name?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: extras?.getParcelable<android.app.Person>("android.callPerson")?.name?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() }
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Call", true) && !it.contains("ongoing call", true) }
            ?: "Call"
        val status = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() } ?: if (ongoing) "Ongoing call" else "Incoming Call"
        val whenElapsed = if (notification.`when` > 0L) {
            (android.os.SystemClock.elapsedRealtime() - (System.currentTimeMillis() - notification.`when`)).coerceAtLeast(0L)
        } else 0L
        return ParsedCall(caller, status, ongoing, whenElapsed)
    }
}
