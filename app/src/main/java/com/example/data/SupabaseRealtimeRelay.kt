package com.example.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight Supabase Realtime Broadcast client for remote/HTTPS mobile gamepads
 * and live camera frame relay (works both on same Wi-Fi via HTTPS and across different houses).
 */
class SupabaseRealtimeRelay(
    private val onPadEvent: (payload: JSONObject) -> Unit
) {
    companion object {
        private const val TAG = "SupabaseRealtimeRelay"
        private const val EVENT_PAD = "pad_event"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicInteger(1)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    private var activeRoomCode: String = ""
    @Volatile
    private var shouldRun = false
    @Volatile
    private var currentSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempts = 0

    @Synchronized
    fun connect(roomCode: String) {
        val normalized = roomCode.trim().uppercase()
        if (normalized.isEmpty()) return
        if (shouldRun && activeRoomCode == normalized && currentSocket != null) return

        activeRoomCode = normalized
        shouldRun = true
        reconnectAttempts = 0
        reconnectJob?.cancel()
        openSocket()
    }

    @Synchronized
    fun switchRoom(newRoomCode: String) {
        disconnectInternal(keepShouldRun = true)
        connect(newRoomCode)
    }

    @Synchronized
    fun stop() {
        shouldRun = false
        disconnectInternal(keepShouldRun = false)
    }

    private fun disconnectInternal(keepShouldRun: Boolean) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        runCatching { currentSocket?.close(1000, "closed") }
        currentSocket = null
        _isConnected.value = false
        if (!keepShouldRun) {
            activeRoomCode = ""
        }
    }

    private fun openSocket() {
        if (!shouldRun || activeRoomCode.isBlank()) return
        runCatching { currentSocket?.cancel() }
        currentSocket = null
        _isConnected.value = false

        val wsBase = SupabaseGamesRepository.SUPABASE_BASE_URL
            .replace("https://", "wss://")
            .replace("http://", "ws://")
        val url = "$wsBase/realtime/v1/websocket?apikey=${SupabaseGamesRepository.SUPABASE_KEY}&vsn=1.0.0"
        val request = Request.Builder().url(url).build()

        val topic = "realtime:pad:$activeRoomCode"
        currentSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== currentSocket) return
                reconnectAttempts = 0
                val joinMsg = JSONObject().apply {
                    put("topic", topic)
                    put("event", "phx_join")
                    put("payload", JSONObject().apply {
                        put("config", JSONObject().apply {
                            put("broadcast", JSONObject().apply {
                                put("self", false)
                                put("ack", false)
                            })
                        })
                    })
                    put("ref", refCounter.getAndIncrement().toString())
                }
                webSocket.send(joinMsg.toString())
                startHeartbeat(webSocket)
                Log.d(TAG, "Connected to Supabase Realtime, joining $topic")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== currentSocket) return
                val root = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (root.optString("event")) {
                    "phx_reply" -> {
                        if (root.optString("topic") == topic) {
                            val status = root.optJSONObject("payload")?.optString("status")
                            if (status == "ok") {
                                _isConnected.value = true
                                Log.d(TAG, "Joined channel $topic")
                            }
                        }
                    }
                    "broadcast" -> {
                        val payloadWrapper = root.optJSONObject("payload") ?: return
                        if (payloadWrapper.optString("event") == EVENT_PAD) {
                            val inner = payloadWrapper.optJSONObject("payload") ?: return
                            onPadEvent(inner)
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== currentSocket) return
                Log.w(TAG, "Realtime WebSocket failure: ${t.message}")
                handleDisconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== currentSocket) return
                Log.d(TAG, "Realtime WebSocket closed ($code): $reason")
                handleDisconnect()
            }
        })
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (shouldRun && webSocket === currentSocket) {
                delay(20_000)
                val hb = JSONObject().apply {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", JSONObject())
                    put("ref", "hb_${refCounter.getAndIncrement()}")
                }
                val sent = runCatching { webSocket.send(hb.toString()) }.getOrDefault(false)
                if (!sent) break
            }
        }
    }

    private fun handleDisconnect() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        currentSocket = null
        _isConnected.value = false
        if (!shouldRun) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val backoff = ((reconnectAttempts + 1) * 1200L).coerceAtMost(6000L)
            reconnectAttempts++
            delay(backoff)
            if (shouldRun) openSocket()
        }
    }

    fun sendBroadcast(payload: JSONObject) {
        val sock = currentSocket ?: return
        val room = activeRoomCode.takeIf { it.isNotBlank() } ?: return
        if (!_isConnected.value) return
        val envelope = JSONObject().apply {
            put("topic", "realtime:pad:$room")
            put("event", "broadcast")
            put("payload", JSONObject().apply {
                put("type", "broadcast")
                put("event", EVENT_PAD)
                put("payload", payload)
            })
            put("ref", refCounter.getAndIncrement().toString())
        }
        runCatching { sock.send(envelope.toString()) }
    }
}
