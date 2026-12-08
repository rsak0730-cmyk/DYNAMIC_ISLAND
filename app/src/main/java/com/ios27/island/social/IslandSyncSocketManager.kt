package com.ios27.island.social

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.min

sealed interface SyncConnectionState {
    data object Disconnected : SyncConnectionState
    data object Connecting : SyncConnectionState
    data object Connected : SyncConnectionState
    data class Failed(val message: String) : SyncConnectionState
}

data class IslandSyncEvent(val type: String, val payload: JSONObject, val senderId: String?, val sentAt: Long?)

/** A foreground-aware relay client. The user supplies a ws:// or wss:// endpoint; no private host is baked in. */
class IslandSyncSocketManager : AutoCloseable {
    private val client = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _connection = MutableStateFlow<SyncConnectionState>(SyncConnectionState.Disconnected)
    val connection = _connection.asStateFlow()
    private val _events = MutableSharedFlow<IslandSyncEvent>(extraBufferCapacity = 48)
    val events = _events.asSharedFlow()

    private var endpoint: String? = null
    private var currentSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var enabled = false
    private var foreground = true
    private var desiredRoom: RoomRequest? = null

    private sealed interface RoomRequest {
        val displayName: String
        data class Create(override val displayName: String) : RoomRequest
        data class Join(val code: String, override val displayName: String) : RoomRequest
    }

    @Synchronized
    fun connect(webSocketUrl: String, displayName: String) {
        val uri = runCatching { java.net.URI(webSocketUrl) }.getOrNull()
        require(uri != null && uri.scheme in setOf("ws", "wss") && !uri.host.isNullOrBlank()) {
            "Use a valid ws:// or wss:// relay URL"
        }
        endpoint = webSocketUrl.trim()
        desiredRoom = desiredRoom ?: RoomRequest.Create(displayName.trim().ifBlank { "Island user" })
        enabled = true
        startReconnectLoop()
    }

    @Synchronized
    fun createRoom(displayName: String) {
        desiredRoom = RoomRequest.Create(displayName.trim().ifBlank { "Island user" })
        sendJson(JSONObject().put("type", "CREATE_ROOM").put("displayName", desiredRoom!!.displayName))
    }

    @Synchronized
    fun joinRoom(code: String, displayName: String) {
        require(code.matches(Regex("\\d{6}"))) { "Room code must contain six digits" }
        desiredRoom = RoomRequest.Join(code, displayName.trim().ifBlank { "Island user" })
        sendJson(JSONObject().put("type", "JOIN_ROOM").put("roomCode", code).put("displayName", desiredRoom!!.displayName))
    }

    fun leaveRoom() {
        sendJson(JSONObject().put("type", "LEAVE_ROOM"))
        synchronized(this) { desiredRoom = null }
    }

    /** Pause network work whenever the hosting UI/service is not foreground-active. */
    @Synchronized
    fun setForegroundActive(active: Boolean) {
        foreground = active
        if (!active) {
            reconnectJob?.cancel(); reconnectJob = null
            currentSocket?.cancel(); currentSocket = null
            _connection.value = SyncConnectionState.Disconnected
        } else if (enabled) startReconnectLoop()
    }

    fun sendFriendPulse(text: String, haptic: Boolean = true, chime: Boolean = false) {
        require(text.isNotBlank() && text.length <= 240)
        sendEvent("FRIEND_PULSE", JSONObject().put("text", text.trim()).put("haptic", haptic).put("chime", chime))
    }

    fun sendNowPlaying(title: String, artist: String, playbackState: String, positionMs: Long, coverColor: String? = null) {
        require(title.length <= 200 && positionMs >= 0)
        val payload = JSONObject().put("title", title).put("artist", artist)
            .put("playbackState", playbackState).put("positionMs", positionMs).put("serverTimestamp", System.currentTimeMillis())
        if (coverColor != null) payload.put("coverColor", coverColor)
        sendEvent("NOW_PLAYING_SYNC", payload)
    }

    fun sendWatchAction(action: String, positionMs: Long? = null, emoji: String? = null) {
        require(action in setOf("PLAY", "PAUSE", "SEEK", "DRIFT_CORRECTION", "REACTION"))
        val payload = JSONObject().put("action", action)
        if (positionMs != null) payload.put("positionMs", positionMs.coerceAtLeast(0))
        if (emoji != null) payload.put("emoji", emoji)
        sendEvent("WATCH_PARTY_SYNC", payload)
    }

    fun sendGameState(game: String, action: String, state: JSONObject) {
        require(game.isNotBlank() && game.length <= 32 && action.isNotBlank() && action.length <= 48)
        sendEvent("MULTIPLAYER_MINI_GAME", JSONObject().put("game", game).put("action", action).put("state", state))
    }

    private fun sendEvent(type: String, payload: JSONObject) = sendJson(JSONObject().put("type", type).put("payload", payload))
    private fun sendJson(json: JSONObject) { currentSocket?.send(json.toString()) }

    @Synchronized
    private fun startReconnectLoop() {
        if (!enabled || !foreground || reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            var backoff = 1_000L
            while (isActive && enabled && foreground) {
                if (currentSocket == null) {
                    val url = endpoint
                    if (url == null) {
                        _connection.value = SyncConnectionState.Failed("Relay URL is not configured")
                        break
                    }
                    _connection.value = SyncConnectionState.Connecting
                    val listener = object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            synchronized(this@IslandSyncSocketManager) { currentSocket = webSocket }
                            _connection.value = SyncConnectionState.Connected
                            backoff = 1_000L
                            when (val room = desiredRoom) {
                                is RoomRequest.Create -> webSocket.send(JSONObject().put("type", "CREATE_ROOM").put("displayName", room.displayName).toString())
                                is RoomRequest.Join -> webSocket.send(JSONObject().put("type", "JOIN_ROOM").put("roomCode", room.code).put("displayName", room.displayName).toString())
                                null -> Unit
                            }
                        }
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            runCatching {
                                val obj = JSONObject(text)
                                val type = obj.optString("type")
                                if (type == "ERROR") _connection.value = SyncConnectionState.Failed(obj.optString("code", "Relay error"))
                                else if (type != "HELLO" && type != "ROOM_JOINED" && type != "ROOM_CREATED" && type != "MEMBER_JOINED" && type != "MEMBER_LEFT") {
                                    _events.tryEmit(IslandSyncEvent(type, obj.optJSONObject("payload") ?: JSONObject(), obj.optString("from").takeIf(String::isNotEmpty), obj.optLong("sentAt").takeIf { it > 0 }))
                                }
                            }
                        }
                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            synchronized(this@IslandSyncSocketManager) { if (currentSocket === webSocket) currentSocket = null }
                            _connection.value = SyncConnectionState.Failed(t.message ?: "Connection failed")
                        }
                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            synchronized(this@IslandSyncSocketManager) { if (currentSocket === webSocket) currentSocket = null }
                            _connection.value = SyncConnectionState.Disconnected
                        }
                    }
                    val request = Request.Builder().url(url).build()
                    currentSocket = client.newWebSocket(request, listener)
                }
                delay(backoff)
                if (currentSocket == null) backoff = min(backoff * 2, 60_000L)
            }
        }
    }

    @Synchronized
    fun disconnect() {
        enabled = false
        reconnectJob?.cancel(); reconnectJob = null
        currentSocket?.close(1000, "Client stopped"); currentSocket = null
        _connection.value = SyncConnectionState.Disconnected
    }

    @Synchronized
    override fun close() {
        disconnect()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}
