package com.ios27.island.stash

import androidx.activity.ComponentActivity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Transparent chooser target that immediately copies received streams into the private stash cache. */
class IslandShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        val share = intent ?: run { finish(); return }
        if (share.action != Intent.ACTION_SEND && share.action != Intent.ACTION_SEND_MULTIPLE) {
            finish(); return
        }
        lifecycleScope.launch {
            var saved = 0
            var failed = false
            val repository = IslandStashRepository.get(applicationContext)
            val uris = LinkedHashSet<Uri>()
            share.clipData?.let { clip ->
                for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(uris::add)
            }
            if (share.action == Intent.ACTION_SEND_MULTIPLE) {
                @Suppress("DEPRECATION")
                val streams = share.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                streams?.forEach(uris::add)
            } else {
                @Suppress("DEPRECATION")
                share.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let(uris::add)
            }
            for (uri in uris) {
                runCatching { repository.stashUri(uri) }.onSuccess { saved++ }.onFailure { failed = true }
            }
            val text = share.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) runCatching { repository.stashText(text) }.onSuccess { saved++ }.onFailure { failed = true }
            withContext(Dispatchers.Main) {
                Toast.makeText(this@IslandShareReceiverActivity, when {
                    saved > 0 && failed -> "Saved $saved item(s); some couldn't be copied"
                    saved > 0 -> "Saved to Island Stash"
                    else -> "Couldn't save shared content"
                }, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }
}
