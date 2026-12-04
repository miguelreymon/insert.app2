package com.example.multiplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.SupabaseRealtimeRelay
import com.example.ui.components.CameraPrankCatalog
import com.example.ui.components.CameraPrankEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

enum class MatchRole {
    NONE,
    HOST_MARIO,
    GUEST_LUIGI
}

data class OnlineTurnMatchState(
    val role: MatchRole = MatchRole.NONE,
    val matchCode: String = "",
    val isConnected: Boolean = false,
    val peerConnected: Boolean = false,
    val peerInGame: Boolean = false,
    val activeTurn: Int = 0, // 0 = Mario (Host), 1 = Luigi (Guest)
    val turnNumber: Int = 1,
    val pendingLaunchSmb3: Boolean = false,
    val world: Int = 1,
    val marioLives: Int = 4,
    val luigiLives: Int = 4,
    val ramDetected: Boolean = false,
    val spectatorFrame: ImageBitmap? = null,
    val remoteCameraFrames: Map<Int, ImageBitmap> = emptyMap(),
    val activeCameraPrank: CameraPrankEvent? = null,
    val statusBanner: String = ""
) {
    val isInMatch: Boolean get() = role != MatchRole.NONE
    val mySlot: Int get() = if (role == MatchRole.GUEST_LUIGI) 1 else 0
    val isMyTurn: Boolean
        get() = when (role) {
            MatchRole.NONE -> true
            MatchRole.HOST_MARIO -> activeTurn == 0
            MatchRole.GUEST_LUIGI -> activeTurn == 1
        }
}

/**
 * Coordinates Two-House Online Turn-Based play for Super Mario Bros. 3 (NES):
 * - Dedicated Supabase Realtime channel (`MATCH_<CODE>`) separate from each TV's mobile gamepad room.
 * - Real FCEUmm save-state handoff (`serializeState` / `unserializeState`) so both houses play the exact same cartridge progression.
 * - Live spectator screen streaming (`tv_frame`) + dual front-camera relay (`match_cam`) + live SMB3 RAM HUD.
 */
object OnlineTurnMatchManager {
    private const val TAG = "OnlineTurnMatch"
    private const val PEER_TIMEOUT_MS = 15_000L
    private const val HANDOFF_CHUNK_CHARS = 24_000
    private const val ROOM_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val decodeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val instanceId = UUID.randomUUID().toString().take(8)
    private val _state = MutableStateFlow(OnlineTurnMatchState())
    val state: StateFlow<OnlineTurnMatchState> = _state.asStateFlow()

    @Volatile
    private var localInGame: Boolean = false
    @Volatile
    private var lastPeerSeenMs: Long = 0L
    @Volatile
    private var lastCamSentMs: Long = 0L
    @Volatile
    private var lastTvFrameSentMs: Long = 0L
    @Volatile
    private var lastHudSentMs: Long = 0L

    // Reassembly buffer for chunked save-state handoffs
    private data class HandoffAccumulator(
        val total: Int,
        val nextTurn: Int,
        val turnNumber: Int,
        val world: Int,
        val marioLives: Int,
        val luigiLives: Int,
        val chunks: MutableMap<Int, String> = ConcurrentHashMap()
    )
    private val handoffBuffers = ConcurrentHashMap<String, HandoffAccumulator>()

    // Conflated spectator frame & remote camera decoders
    @Volatile
    private var pendingSpectatorB64: String? = null
    private val decodingSpectator = AtomicBoolean(false)

    private val pendingCamB64 = ConcurrentHashMap<Int, String>()
    private val decodingCam = ConcurrentHashMap<Int, AtomicBoolean>()

    // Hooked by EmulatorScreen while active; if state arrives earlier, stored in pendingIncomingTurnState
    @Volatile
    var onApplyRemoteTurnState: ((stateBytes: ByteArray, nextTurn: Int, turnNumber: Int) -> Unit)? = null
    @Volatile
    var pendingIncomingTurnState: Triple<ByteArray, Int, Int>? = null

    private var heartbeatJob: Job? = null
    private var prankClearJob: Job? = null
    @Volatile
    private var prankSeq: Long = 1L

    private val relay = SupabaseRealtimeRelay { payload ->
        handleIncoming(payload)
    }

    init {
        scope.launch {
            relay.isConnected.collect { connected ->
                val cur = _state.value
                if (cur.isInMatch && cur.isConnected != connected) {
                    _state.value = _state.value.copy(isConnected = connected)
                    if (connected) {
                        sendPresence("match_hello")
                    }
                }
            }
        }
    }

    fun generateMatchCode(): String {
        return buildString(6) {
            repeat(6) { append(ROOM_CHARS[Random.nextInt(ROOM_CHARS.length)]) }
        }
    }

    @Synchronized
    fun hostMatch(matchCode: String): String {
        val code = matchCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(8)
            .ifBlank { generateMatchCode() }
        resetTransientState()
        _state.value = OnlineTurnMatchState(
            role = MatchRole.HOST_MARIO,
            matchCode = code,
            isConnected = false,
            peerConnected = false,
            activeTurn = 0,
            turnNumber = 1,
            statusBanner = "Sala $code creada · Esperando a Luigi (Casa 2)"
        )
        relay.switchRoom("MATCH_$code")
        startHeartbeatLoop()
        Log.d(TAG, "Hosting SMB3 online match in MATCH_$code")
        return code
    }

    @Synchronized
    fun joinMatch(matchCode: String): String {
        val code = matchCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(8)
        if (code.length < 4) return ""
        resetTransientState()
        _state.value = OnlineTurnMatchState(
            role = MatchRole.GUEST_LUIGI,
            matchCode = code,
            isConnected = false,
            peerConnected = false,
            activeTurn = 0,
            turnNumber = 1,
            statusBanner = "Conectando a sala $code como Luigi…"
        )
        relay.switchRoom("MATCH_$code")
        startHeartbeatLoop()
        Log.d(TAG, "Joining SMB3 online match in MATCH_$code as GUEST_LUIGI")
        return code
    }

    @Synchronized
    fun leaveMatch() {
        if (_state.value.isInMatch) {
            runCatching {
                relay.sendBroadcast(JSONObject().apply {
                    put("t", "match_leave")
                    put("sid", instanceId)
                })
            }
        }
        heartbeatJob?.cancel()
        heartbeatJob = null
        relay.stop()
        localInGame = false
        resetTransientState()
        _state.value = OnlineTurnMatchState()
        Log.d(TAG, "Left SMB3 online match")
    }

    private fun resetTransientState() {
        handoffBuffers.clear()
        pendingIncomingTurnState = null
        pendingSpectatorB64 = null
        pendingCamB64.clear()
        lastPeerSeenMs = 0L
        prankClearJob?.cancel()
        prankClearJob = null
    }

    fun consumePendingLaunchSmb3() {
        if (_state.value.pendingLaunchSmb3) {
            _state.value = _state.value.copy(pendingLaunchSmb3 = false)
        }
    }

    fun notifyLocalInGame(inGame: Boolean) {
        localInGame = inGame
        val cur = _state.value
        if (!cur.isInMatch) return
        if (inGame && cur.role == MatchRole.HOST_MARIO) {
            relay.sendBroadcast(JSONObject().apply {
                put("t", "match_start_smb3")
                put("sid", instanceId)
                put("turn", cur.activeTurn)
                put("tn", cur.turnNumber)
            })
        } else {
            sendPresence("match_hello")
        }
    }

    fun pushLocalCameraFrame(jpegBytesBase64: String) {
        val cur = _state.value
        if (!cur.isInMatch || !cur.isConnected || !cur.peerConnected) return
        val now = System.currentTimeMillis()
        if (now - lastCamSentMs < 120L) return
        lastCamSentMs = now
        val playerSlot = if (cur.role == MatchRole.HOST_MARIO) 1 else 2
        relay.sendBroadcast(JSONObject().apply {
            put("t", "match_cam")
            put("sid", instanceId)
            put("slot", playerSlot)
            put("img", jpegBytesBase64)
        })
    }

    fun sendCameraPrank(prankId: String) {
        val cur = _state.value
        val cleanPrank = prankId.trim()
        if (!cur.isInMatch || cleanPrank.isBlank()) return
        val targetSlot = if (cur.role == MatchRole.HOST_MARIO) 2 else 1
        applyCameraPrank(targetSlot = targetSlot, prankId = cleanPrank)
        if (!cur.isConnected) return
        relay.sendBroadcast(JSONObject().apply {
            put("t", "match_cam_prank")
            put("sid", instanceId)
            put("slot", targetSlot)
            put("prank", cleanPrank)
        })
    }

    private fun applyCameraPrank(targetSlot: Int, prankId: String) {
        val id = prankSeq++
        val event = CameraPrankEvent(id = id, targetSlot = targetSlot, prankId = prankId)
        _state.value = _state.value.copy(activeCameraPrank = event)
        prankClearJob?.cancel()
        prankClearJob = scope.launch {
            delay(CameraPrankCatalog.PRANK_DURATION_MS)
            val current = _state.value
            if (current.activeCameraPrank?.id == id) {
                _state.value = current.copy(activeCameraPrank = null)
            }
        }
    }

    fun pushActiveTvFrame(jpegBytesBase64: String) {
        val cur = _state.value
        if (!cur.isInMatch || !cur.isConnected || !cur.peerConnected || !cur.isMyTurn) return
        val now = System.currentTimeMillis()
        if (now - lastTvFrameSentMs < 90L) return
        lastTvFrameSentMs = now
        relay.sendBroadcast(JSONObject().apply {
            put("t", "match_tv_frame")
            put("sid", instanceId)
            put("img", jpegBytesBase64)
        })
    }

    fun publishHud(snapshot: Smb3RamSnapshot) {
        val cur = _state.value
        if (!cur.isInMatch || !cur.isMyTurn) return
        _state.value = cur.copy(
            world = snapshot.world,
            marioLives = snapshot.marioLives,
            luigiLives = snapshot.luigiLives,
            ramDetected = true
        )
        val now = System.currentTimeMillis()
        if (!cur.isConnected || !cur.peerConnected || now - lastHudSentMs < 700L) return
        lastHudSentMs = now
        relay.sendBroadcast(JSONObject().apply {
            put("t", "match_hud")
            put("sid", instanceId)
            put("turn", cur.activeTurn)
            put("tn", cur.turnNumber)
            put("w", snapshot.world)
            put("ml", snapshot.marioLives)
            put("ll", snapshot.luigiLives)
        })
    }

    fun sendTurnHandoff(rawStateBytes: ByteArray, nextTurn: Int, snapshot: Smb3RamSnapshot?) {
        val cur = _state.value
        if (!cur.isInMatch || !cur.isMyTurn) return
        val nextTurnNumber = cur.turnNumber + 1
        val world = snapshot?.world ?: cur.world
        val mLives = snapshot?.marioLives ?: cur.marioLives
        val lLives = snapshot?.luigiLives ?: cur.luigiLives

        _state.value = cur.copy(
            activeTurn = nextTurn,
            turnNumber = nextTurnNumber,
            world = world,
            marioLives = mLives,
            luigiLives = lLives,
            spectatorFrame = null,
            statusBanner = if (nextTurn == 0) "Relevo enviado · Turno de Mario" else "Relevo enviado · Turno de Luigi"
        )

        scope.launch {
            val gz = Smb3StateParser.gzipCompress(rawStateBytes)
            val b64 = Base64.encodeToString(gz, Base64.NO_WRAP)
            val handoffId = UUID.randomUUID().toString().take(8)
            val totalChunks = ((b64.length + HANDOFF_CHUNK_CHARS - 1) / HANDOFF_CHUNK_CHARS).coerceAtLeast(1)
            for (idx in 0 until totalChunks) {
                val start = idx * HANDOFF_CHUNK_CHARS
                val end = minOf(b64.length, start + HANDOFF_CHUNK_CHARS)
                val part = b64.substring(start, end)
                relay.sendBroadcast(JSONObject().apply {
                    put("t", "match_handoff")
                    put("sid", instanceId)
                    put("hid", handoffId)
                    put("idx", idx)
                    put("tot", totalChunks)
                    put("nt", nextTurn)
                    put("tn", nextTurnNumber)
                    put("w", world)
                    put("ml", mLives)
                    put("ll", lLives)
                    put("d", part)
                })
                if (totalChunks > 1) delay(15)
            }
            Log.d(TAG, "Sent SMB3 turn handoff #$nextTurnNumber -> player=$nextTurn (${rawStateBytes.size}B raw, ${gz.size}B gz, $totalChunks chunks)")
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (_state.value.isInMatch) {
                if (relay.isConnected.value) {
                    sendPresence("match_hello")
                }
                val now = System.currentTimeMillis()
                val cur = _state.value
                if (cur.peerConnected && lastPeerSeenMs > 0L && now - lastPeerSeenMs > PEER_TIMEOUT_MS) {
                    _state.value = cur.copy(
                        peerConnected = false,
                        peerInGame = false,
                        spectatorFrame = null,
                        remoteCameraFrames = emptyMap(),
                        statusBanner = "Se perdió conexión con la otra casa…"
                    )
                }
                delay(4_000)
            }
        }
    }

    private fun sendPresence(type: String) {
        val cur = _state.value
        if (!cur.isInMatch) return
        relay.sendBroadcast(JSONObject().apply {
            put("t", type)
            put("sid", instanceId)
            put("role", cur.role.name)
            put("inGame", localInGame)
            put("turn", cur.activeTurn)
            put("tn", cur.turnNumber)
        })
    }

    private fun handleIncoming(json: JSONObject) {
        val cur = _state.value
        if (!cur.isInMatch) return
        val senderId = json.optString("sid")
        if (senderId.isBlank() || senderId == instanceId) return

        lastPeerSeenMs = System.currentTimeMillis()
        val msgType = json.optString("t")

        when (msgType) {
            "match_hello" -> {
                val peerInGame = json.optBoolean("inGame", false)
                val shouldAutoLaunch = cur.role == MatchRole.GUEST_LUIGI &&
                    peerInGame && !localInGame && !cur.pendingLaunchSmb3
                val remoteTurn = json.optInt("turn", cur.activeTurn)
                val remoteTn = json.optInt("tn", cur.turnNumber)
                val wasPeerConnected = cur.peerConnected
                _state.value = cur.copy(
                    peerConnected = true,
                    peerInGame = peerInGame,
                    activeTurn = if (cur.role == MatchRole.GUEST_LUIGI && remoteTn > cur.turnNumber) remoteTurn else cur.activeTurn,
                    turnNumber = if (cur.role == MatchRole.GUEST_LUIGI && remoteTn > cur.turnNumber) remoteTn else cur.turnNumber,
                    pendingLaunchSmb3 = cur.pendingLaunchSmb3 || shouldAutoLaunch,
                    statusBanner = if (cur.role == MatchRole.HOST_MARIO) {
                        "¡Casa 2 (Luigi) conectada!"
                    } else if (peerInGame) {
                        "¡Casa 1 jugando a Mario 3! Sincronizando…"
                    } else {
                        "Conectado a Casa 1 (Mario) · Esperando partida"
                    }
                )
                if (!wasPeerConnected) {
                    sendPresence("match_hello")
                }
            }
            "match_start_smb3" -> {
                val shouldLaunch = cur.role == MatchRole.GUEST_LUIGI && !localInGame
                _state.value = cur.copy(
                    peerConnected = true,
                    peerInGame = true,
                    activeTurn = json.optInt("turn", 0),
                    turnNumber = json.optInt("tn", 1),
                    pendingLaunchSmb3 = cur.pendingLaunchSmb3 || shouldLaunch,
                    statusBanner = "¡Mario ha iniciado Super Mario Bros. 3!"
                )
            }
            "match_leave" -> {
                _state.value = cur.copy(
                    peerConnected = false,
                    peerInGame = false,
                    spectatorFrame = null,
                    remoteCameraFrames = emptyMap(),
                    statusBanner = "La otra casa salió de la sala"
                )
            }
            "match_tv_frame" -> {
                if (cur.isMyTurn) return
                val raw = json.optString("img", "")
                if (raw.isNotBlank()) {
                    scheduleSpectatorDecode(raw)
                }
            }
            "match_cam" -> {
                val slot = json.optInt("slot", 0)
                if (slot in 1..2) {
                    val raw = json.optString("img", "")
                    if (raw.isNotBlank()) {
                        scheduleCamDecode(slot, raw)
                    }
                }
            }
            "match_cam_prank" -> {
                val targetSlot = json.optInt("slot", 0)
                val prankId = json.optString("prank", "").trim()
                if (targetSlot in 1..2 && prankId.isNotBlank()) {
                    applyCameraPrank(targetSlot = targetSlot, prankId = prankId)
                }
            }
            "match_hud" -> {
                if (cur.isMyTurn) return
                _state.value = cur.copy(
                    peerConnected = true,
                    peerInGame = true,
                    world = json.optInt("w", cur.world),
                    marioLives = json.optInt("ml", cur.marioLives),
                    luigiLives = json.optInt("ll", cur.luigiLives),
                    ramDetected = true
                )
            }
            "match_handoff" -> {
                val hid = json.optString("hid")
                val idx = json.optInt("idx", -1)
                val total = json.optInt("tot", 1).coerceIn(1, 32)
                val nextTurn = json.optInt("nt", cur.mySlot)
                val nextTurnNum = json.optInt("tn", cur.turnNumber + 1)
                val world = json.optInt("w", cur.world)
                val mLives = json.optInt("ml", cur.marioLives)
                val lLives = json.optInt("ll", cur.luigiLives)
                val part = json.optString("d", "")
                if (hid.isBlank() || idx < 0 || idx >= total || part.isBlank()) return

                val acc = handoffBuffers.getOrPut(hid) {
                    HandoffAccumulator(
                        total = total,
                        nextTurn = nextTurn,
                        turnNumber = nextTurnNum,
                        world = world,
                        marioLives = mLives,
                        luigiLives = lLives
                    )
                }
                acc.chunks[idx] = part
                if (acc.chunks.size >= acc.total) {
                    handoffBuffers.remove(hid)
                    val joinedB64 = buildString {
                        for (i in 0 until acc.total) {
                            append(acc.chunks[i] ?: return)
                        }
                    }
                    val gzBytes = runCatching { Base64.decode(joinedB64, Base64.DEFAULT) }.getOrNull() ?: return
                    val rawState = Smb3StateParser.gzipDecompress(gzBytes) ?: return

                    _state.value = _state.value.copy(
                        peerConnected = true,
                        peerInGame = true,
                        activeTurn = acc.nextTurn,
                        turnNumber = acc.turnNumber,
                        world = acc.world,
                        marioLives = acc.marioLives,
                        luigiLives = acc.luigiLives,
                        ramDetected = true,
                        spectatorFrame = null,
                        statusBanner = if (acc.nextTurn == _state.value.mySlot) {
                            "¡ES TU TURNO!"
                        } else {
                            "Turno de la otra casa"
                        }
                    )

                    val hook = onApplyRemoteTurnState
                    if (hook != null) {
                        hook(rawState, acc.nextTurn, acc.turnNumber)
                    } else {
                        pendingIncomingTurnState = Triple(rawState, acc.nextTurn, acc.turnNumber)
                    }
                }
            }
        }
    }

    private fun scheduleSpectatorDecode(b64: String) {
        pendingSpectatorB64 = b64
        if (!decodingSpectator.compareAndSet(false, true)) return
        decodeScope.launch {
            try {
                while (true) {
                    val next = pendingSpectatorB64
                    pendingSpectatorB64 = null
                    if (next == null || !_state.value.isInMatch || _state.value.isMyTurn) break
                    val bytes = runCatching { Base64.decode(next, Base64.DEFAULT) }.getOrNull() ?: continue
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull() ?: continue
                    if (bmp.width > 0 && bmp.height > 0 && !_state.value.isMyTurn) {
                        _state.value = _state.value.copy(spectatorFrame = bmp.asImageBitmap())
                    }
                }
            } finally {
                decodingSpectator.set(false)
                if (pendingSpectatorB64 != null && _state.value.isInMatch && !_state.value.isMyTurn) {
                    val retry = pendingSpectatorB64
                    pendingSpectatorB64 = null
                    if (retry != null) scheduleSpectatorDecode(retry)
                }
            }
        }
    }

    private fun scheduleCamDecode(slot: Int, b64: String) {
        pendingCamB64[slot] = b64
        val flag = decodingCam.getOrPut(slot) { AtomicBoolean(false) }
        if (!flag.compareAndSet(false, true)) return
        decodeScope.launch {
            try {
                while (true) {
                    val next = pendingCamB64.remove(slot) ?: break
                    if (!_state.value.isInMatch) break
                    val bytes = runCatching { Base64.decode(next, Base64.DEFAULT) }.getOrNull() ?: continue
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull() ?: continue
                    if (bmp.width > 0 && bmp.height > 0 && _state.value.isInMatch) {
                        val cur = _state.value
                        _state.value = cur.copy(remoteCameraFrames = cur.remoteCameraFrames + (slot to bmp.asImageBitmap()))
                    }
                }
            } finally {
                flag.set(false)
                if (pendingCamB64.containsKey(slot) && _state.value.isInMatch) {
                    val retry = pendingCamB64.remove(slot)
                    if (retry != null) scheduleCamDecode(slot, retry)
                }
            }
        }
    }
}
