package com.ios27.island.service

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem

/** Sharesheet entry point that stashes shared text or URI without uploading or modifying it. */
class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IslandConfigStore.init(applicationContext)
        if (IslandConfigStore.config.value.enableShareAndGo) receive(intent)
        runCatching { startActivity(Intent(this, com.ios27.island.ui.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)) }
        finish()
    }

    private fun receive(incoming: Intent) {
        val mime = incoming.type ?: "text/plain"
        val text = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val uri = when (incoming.action) {
            Intent.ACTION_SEND -> incoming.getParcelableExtraCompat(Intent.EXTRA_STREAM)
            Intent.ACTION_SEND_MULTIPLE -> incoming.getParcelableArrayListExtraCompat(Intent.EXTRA_STREAM)?.firstOrNull()
            else -> null
        }
        val label = text.takeIf(String::isNotBlank) ?: uri?.lastPathSegment ?: "Shared content"
        IslandStateBus.addPocketItem(LiveActivityItem.PocketItem(
            id = "pocket:${SystemClock.elapsedRealtime()}", packageName = incoming.getPackage().orEmpty(),
            title = label.take(60), mimeType = mime, text = text, uri = uri?.toString(),
            expiresAtMillis = SystemClock.elapsedRealtime() + 5 * 60_000L
        ))
        IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
    }

    @Suppress("DEPRECATION")
    private fun Intent.getParcelableExtraCompat(key: String): android.net.Uri? =
        if (android.os.Build.VERSION.SDK_INT >= 33) getParcelableExtra(key, android.net.Uri::class.java) else getParcelableExtra(key)

    @Suppress("DEPRECATION")
    private fun Intent.getParcelableArrayListExtraCompat(key: String): ArrayList<android.net.Uri>? =
        if (android.os.Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(key, android.net.Uri::class.java) else getParcelableArrayListExtra(key)
}
