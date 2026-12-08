package com.ios27.island.stash

import android.content.ClipData
import android.content.ClipDescription
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.View.DRAG_FLAG_GLOBAL
import android.view.View.DRAG_FLAG_GLOBAL_URI_READ
import android.view.View.OnDragListener
import android.view.DragEvent
import com.ios27.island.data.IslandStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class StashDropPreview(val label: String, val mimeType: String, val topProximity: Boolean)

/** Owns cross-app drop intake and reverse drag-out from the transparent overlay host. */
class IslandDragController(
    private val repository: IslandStashRepository,
    private val scope: CoroutineScope,
    private val onPreview: (StashDropPreview?) -> Unit = { IslandStateBus.setDropPreview(it?.label) }
) : OnDragListener {
    private var root: View? = null
    private var inProximity = false

    fun attach(view: View) {
        root = view
        view.setOnDragListener(this)
    }

    override fun onDrag(view: View, event: DragEvent): Boolean {
        return when (event.action) {
        DragEvent.ACTION_DRAG_STARTED -> event.clipDescription?.hasMimeType("*/*") == true ||
            event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true ||
            event.clipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST) == true
        DragEvent.ACTION_DRAG_ENTERED -> {
            IslandStateBus.setReceivingDrop(true)
            true
        }
        DragEvent.ACTION_DRAG_LOCATION -> {
            IslandStateBus.setReceivingDrop(true)
            val top = event.y <= view.height * 0.15f
            if (top && !inProximity) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            inProximity = top
            val clipItem = event.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
            val uri = clipItem?.uri
            val mime = event.clipDescription?.getMimeType(0).orEmpty()
            val name = uri?.lastPathSegment?.substringAfterLast('/') ?: clipItem?.text?.toString()?.take(40) ?: "Shared item"
            onPreview(StashDropPreview(name, mime, top))
            true
        }
        DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
            IslandStateBus.setReceivingDrop(false)
            inProximity = false
            onPreview(null)
            true
        }
        DragEvent.ACTION_DROP -> {
            IslandStateBus.setReceivingDrop(false)
            inProximity = false
            onPreview(null)
            val clip = event.clipData ?: return false
            scope.launch(Dispatchers.IO) {
                for (index in 0 until clip.itemCount) {
                    val item = clip.getItemAt(index)
                    val uri = item.uri ?: item.intent?.data
                    runCatching {
                        when {
                            uri != null -> repository.stashUri(uri)
                            !item.coerceToText(view.context).isNullOrBlank() -> repository.stashText(item.coerceToText(view.context).toString())
                            else -> Unit
                        }
                    }
                }
            }
            true
        }
        else -> false
        }
    }

    fun startDragOut(itemId: String): Boolean {
        val source = root ?: return false
        val item = repository.items.value.firstOrNull { it.id == itemId } ?: return false
        val clip = when {
            item.contentUri != null -> ClipData.newUri(source.context.contentResolver, item.displayName, android.net.Uri.parse(item.contentUri))
            item.text != null -> ClipData.newPlainText(item.displayName, item.text)
            else -> return false
        }
        IslandStateBus.setMode(if (IslandStateBus.state.value.activities.isEmpty()) com.ios27.island.data.IslandMode.IDLE else com.ios27.island.data.IslandMode.COMPACT)
        return source.startDragAndDrop(clip, View.DragShadowBuilder(source), item, DRAG_FLAG_GLOBAL or DRAG_FLAG_GLOBAL_URI_READ)
    }
}
