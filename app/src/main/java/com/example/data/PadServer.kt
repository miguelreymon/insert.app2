package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.ui.components.CameraPrankCatalog
import com.example.ui.components.CameraPrankEvent
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.withCharset
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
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
import java.net.BindException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

data class SabotagePadState(
    val active: Boolean = false,
    val remaining: Int = 5,
    val max: Int = 5,
    val busy: Boolean = false,
    val activeTypeId: String = "",
    val includeSlotZero: Boolean = false
)

class PadServer(
    private val appContext: Context,
    val defaultPort: Int = 8080,
    private val onButton: (player: Int, button: String, down: Boolean) -> Unit,
    private val onAxis: (player: Int, stick: String, x: Float, y: Float) -> Unit = { _, _, _, _ -> },
    private val onMenu: (player: Int) -> Unit
) {
    companion object {
        private const val TAG = "PadServer"
        private const val PREFS_NAME = "insert_coins_dashboard_theme"
        private const val KEY_ROOM_CODE = "pad_room_code"
        private const val ROOM_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val REMOTE_TIMEOUT_MS = 18_000L
        const val DEFAULT_ONLINE_PAD_URL = "https://insertcoinscamara.vercel.app"

        private fun generateRoomCode(): String {
            return buildString(6) {
                repeat(6) {
                    append(ROOM_CHARS[Random.nextInt(ROOM_CHARS.length)])
                }
            }
        }
    }

    private data class RemoteClientInfo(
        val cid: String,
        @Volatile var lastSeenMs: Long
    )

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val decodeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val currentSystem = MutableStateFlow("nes")

    private val _activePort = MutableStateFlow(defaultPort)
    val activePort: StateFlow<Int> = _activePort.asStateFlow()

    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _serverError = MutableStateFlow<String?>(null)
    val serverError: StateFlow<String?> = _serverError.asStateFlow()

    private val _roomCode = MutableStateFlow(loadOrCreateRoomCode())
    val roomCode: StateFlow<String> = _roomCode.asStateFlow()

    private val _connectedPlayers = MutableStateFlow<Set<Int>>(emptySet())
    val connectedPlayers: StateFlow<Set<Int>> = _connectedPlayers.asStateFlow()

    private val _cameraRequested = MutableStateFlow(false)
    val cameraRequested: StateFlow<Boolean> = _cameraRequested.asStateFlow()

    private val _cameraFrames = MutableStateFlow<Map<Int, ImageBitmap>>(emptyMap())
    val cameraFrames: StateFlow<Map<Int, ImageBitmap>> = _cameraFrames.asStateFlow()

    private val _localCameraPrank = MutableStateFlow<CameraPrankEvent?>(null)
    val localCameraPrank: StateFlow<CameraPrankEvent?> = _localCameraPrank.asStateFlow()

    private val sessions = ConcurrentHashMap<Int, DefaultWebSocketSession>()
    private val remoteClients = ConcurrentHashMap<Int, RemoteClientInfo>()
    private val pressed = ConcurrentHashMap<Int, MutableSet<String>>()
    private val manualSkinPlayers = ConcurrentHashMap<Int, Boolean>()

    // Conflated per-player video frame queue so slow frames never pile up
    private val pendingCameraBase64 = ConcurrentHashMap<Int, String>()
    private val decodingPlayer = ConcurrentHashMap<Int, AtomicBoolean>()

    @Volatile
    private var cameraSettingEnabled: Boolean = false
    @Volatile
    private var inGameplay: Boolean = false
    @Volatile
    private var sabotageState: SabotagePadState = SabotagePadState()
    @Volatile
    var onLocalCameraFrameBase64: ((playerNum: Int, base64: String) -> Unit)? = null
    @Volatile
    var onCameraPrank: ((playerNum: Int, prankId: String) -> Unit)? = null
    @Volatile
    var onSabotageTrigger: ((playerNum: Int, typeId: String) -> Unit)? = null

    private var engine: EmbeddedServer<*, *>? = null
    private var reaperJob: Job? = null
    private var localPrankClearJob: Job? = null
    @Volatile
    private var localPrankSeq: Long = 1L

    private val realtimeRelay = SupabaseRealtimeRelay { payload ->
        handleRemoteRealtimeMessage(payload)
    }
    val isRealtimeConnected: StateFlow<Boolean> = realtimeRelay.isConnected

    private fun loadOrCreateRoomCode(): String {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_ROOM_CODE, null)?.trim()?.uppercase()
        if (!existing.isNullOrBlank() && existing.length in 4..8) {
            return existing
        }
        val created = generateRoomCode()
        prefs.edit().putString(KEY_ROOM_CODE, created).apply()
        return created
    }

    fun regenerateRoomCode(): String {
        val fresh = generateRoomCode()
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROOM_CODE, fresh)
            .apply()
        _roomCode.value = fresh
        remoteClients.keys.toList().forEach { slot -> cleanupSlot(slot, removeLocal = false) }
        realtimeRelay.switchRoom(fresh)
        return fresh
    }

    @Synchronized
    fun start() {
        realtimeRelay.connect(_roomCode.value)
        startReaperLoop()

        if (engine != null && _isServerRunning.value) return

        runCatching { System.setProperty("io.ktor.development", "false") }
        val candidatePorts = listOf(defaultPort, 8088, 8888, 8081)
        for (portToTry in candidatePorts) {
            try {
                _serverError.value = null
                val newEngine = embeddedServer(
                    CIO,
                    port = portToTry,
                    host = "0.0.0.0",
                    watchPaths = emptyList()
                ) {
                    install(WebSockets) {
                        pingPeriod = 15.seconds
                        timeout = 30.seconds
                    }

                    routing {
                        get("/") {
                            call.response.headers.append("Access-Control-Allow-Origin", "*")
                            call.response.headers.append("Cache-Control", "no-cache, no-store, must-revalidate")
                            call.respondText(
                                "🎮 Insert Coins TV Gamepad Server activo en puerto $portToTry.<br>" +
                                        "Entra a <a href=\"/pad\">/pad</a> para jugar.",
                                ContentType.Text.Html.withCharset(Charsets.UTF_8)
                            )
                        }

                        get("/pad") {
                            call.response.headers.append("Access-Control-Allow-Origin", "*")
                            call.response.headers.append("Cache-Control", "no-cache, no-store, must-revalidate")

                            val rawSys = call.request.queryParameters["sys"]
                            val resolvedSys = InputBridge.resolveSystemId(rawSys ?: currentSystem.value)
                            val assetPath = InputBridge.getPadAssetPath(resolvedSys)
                            val htmlString = try {
                                appContext.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
                            } catch (_: Exception) {
                                try {
                                    appContext.assets.open("pad/pad-nes.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error reading pad HTML from assets", e)
                                    null
                                }
                            }

                            if (htmlString != null) {
                                call.respondText(htmlString, ContentType.Text.Html.withCharset(Charsets.UTF_8))
                            } else {
                                call.respondText("Error: plantilla de mando no encontrada en assets.", ContentType.Text.Plain)
                            }
                        }

                        get("/web-pad.html") {
                            call.response.headers.append("Access-Control-Allow-Origin", "*")
                            call.response.header(
                                HttpHeaders.ContentDisposition,
                                "attachment; filename=\"index.html\""
                            )
                            val htmlString = runCatching {
                                appContext.assets.open("pad/web-pad.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
                            }.getOrNull()
                            if (htmlString != null) {
                                call.respondText(htmlString, ContentType.Text.Html.withCharset(Charsets.UTF_8))
                            } else {
                                call.respondText("Archivo web-pad no disponible.", ContentType.Text.Plain)
                            }
                        }

                        webSocket("/ws") {
                            val slot = (0..3).firstOrNull {
                                !sessions.containsKey(it) && !remoteClients.containsKey(it)
                            }
                            if (slot == null) {
                                close(CloseReason(CloseReason.Codes.TRY_AGAIN_LATER, "Sala llena (máximo 4 jugadores)"))
                                return@webSocket
                            }

                            sessions[slot] = this
                            pressed[slot] = ConcurrentHashMap.newKeySet()
                            val playerNum = slot + 1

                            refreshConnectedPlayers()
                            Log.d(TAG, "Jugador $playerNum conectado desde WebSocket local")

                            try {
                                val camFlag = _cameraRequested.value
                                val helloJson = JSONObject().apply {
                                    put("t", "hello")
                                    put("player", playerNum)
                                    put("cam", camFlag)
                                    put("sab", sabotageJsonForSlot(slot))
                                }
                                send(Frame.Text(helloJson.toString()))
                                for (frame in incoming) {
                                    if (frame is Frame.Text) {
                                        handleMessage(slot, frame.readText())
                                    }
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "WebSocket error para jugador $playerNum", e)
                            } finally {
                                cleanupSlot(slot, removeLocal = true)
                                Log.d(TAG, "Jugador $playerNum desconectado (local WS). Botones liberados.")
                            }
                        }
                    }
                }

                newEngine.start(wait = false)
                engine = newEngine
                _activePort.value = portToTry
                _isServerRunning.value = true
                Log.d(TAG, "PadServer iniciado con éxito en http://0.0.0.0:$portToTry/pad (Sala ${_roomCode.value})")
                return
            } catch (bindEx: BindException) {
                Log.w(TAG, "Puerto $portToTry en uso, probando siguiente puerto...", bindEx)
            } catch (t: Throwable) {
                Log.e(TAG, "Error iniciando PadServer en puerto $portToTry", t)
                _serverError.value = t.localizedMessage ?: "Error al iniciar servidor"
            }
        }
        _isServerRunning.value = false
    }

    private fun startReaperLoop() {
        if (reaperJob?.isActive == true) return
        reaperJob = ioScope.launch {
            while (true) {
                delay(4000)
                val now = System.currentTimeMillis()
                val staleSlots = remoteClients.entries
                    .filter { now - it.value.lastSeenMs > REMOTE_TIMEOUT_MS }
                    .map { it.key }
                staleSlots.forEach { slot ->
                    Log.d(TAG, "Expirando mando remoto inactivo en slot ${slot + 1}")
                    cleanupSlot(slot, removeLocal = false)
                }
            }
        }
    }

    private fun refreshConnectedPlayers() {
        val active = (sessions.keys + remoteClients.keys).map { it + 1 }.toSet()
        _connectedPlayers.value = active
    }

    private fun cleanupSlot(slot: Int, removeLocal: Boolean) {
        pressed.remove(slot)?.forEach { btn ->
            onButton(slot, btn, false)
        }
        onAxis(slot, "L", 0f, 0f)
        onAxis(slot, "R", 0f, 0f)
        manualSkinPlayers.remove(slot)
        if (removeLocal) {
            sessions.remove(slot)
        } else {
            remoteClients.remove(slot)
        }
        removeCameraFrame(slot + 1)
        refreshConnectedPlayers()
    }

    private fun allocateOrFindRemoteSlot(cid: String): Int? {
        val now = System.currentTimeMillis()
        remoteClients.entries.firstOrNull { it.value.cid == cid }?.let { entry ->
            entry.value.lastSeenMs = now
            return entry.key
        }
        val freeSlot = (0..3).firstOrNull {
            !sessions.containsKey(it) && !remoteClients.containsKey(it)
        } ?: return null
        remoteClients[freeSlot] = RemoteClientInfo(cid = cid, lastSeenMs = now)
        pressed[freeSlot] = ConcurrentHashMap.newKeySet()
        refreshConnectedPlayers()
        Log.d(TAG, "Jugador ${freeSlot + 1} conectado vía Supabase Realtime (cid=$cid)")
        return freeSlot
    }

    private fun handleRemoteRealtimeMessage(json: JSONObject) {
        val type = json.optString("t")
        if (type.isBlank()) return
        val cid = json.optString("cid").trim()
        if (cid.isBlank()) return

        if (type == "leave") {
            val slot = remoteClients.entries.firstOrNull { it.value.cid == cid }?.key ?: return
            cleanupSlot(slot, removeLocal = false)
            return
        }

        val slot = allocateOrFindRemoteSlot(cid)
        if (slot == null) {
            if (type == "join") {
                realtimeRelay.sendBroadcast(
                    JSONObject().apply {
                        put("t", "bye")
                        put("cid", cid)
                        put("reason", "Sala llena (máximo 4 jugadores)")
                    }
                )
            }
            return
        }

        if (type == "join") {
            val clientSys = json.optString("sys", "")
            val isManual = json.optBoolean("manual", false)
            manualSkinPlayers[slot] = isManual
            val activeSys = InputBridge.resolveSystemId(currentSystem.value)
            val playerNum = slot + 1
            realtimeRelay.sendBroadcast(
                JSONObject().apply {
                    put("t", "hello")
                    put("cid", cid)
                    put("player", playerNum)
                    put("cam", _cameraRequested.value)
                    put("sys", activeSys)
                    put("sab", sabotageJsonForSlot(slot))
                }
            )
            if (!isManual && clientSys != activeSys) {
                sendSkin(slot, activeSys)
            }
            return
        }

        processCommonMessage(slot, json)
    }

    private fun handleMessage(slot: Int, text: String) {
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (json.optString("t")) {
            "join" -> {
                val clientSys = json.optString("sys", "")
                val isManual = json.optBoolean("manual", false)
                manualSkinPlayers[slot] = isManual
                val activeSys = InputBridge.resolveSystemId(currentSystem.value)
                if (!isManual && clientSys != activeSys) {
                    sendSkin(slot, activeSys)
                }
                sendCameraStateToLocalSlot(slot, _cameraRequested.value)
                sendSabotageStateToSlot(slot)
            }
            else -> processCommonMessage(slot, json)
        }
    }

    private fun processCommonMessage(slot: Int, json: JSONObject) {
        when (json.optString("t")) {
            "btn" -> {
                if (isSlotSaboteur(slot)) return
                val button = json.optString("b")
                val isDown = json.optInt("d", 0) == 1
                if (button.isNotBlank()) {
                    if (isDown) {
                        pressed.getOrPut(slot) { ConcurrentHashMap.newKeySet() }.add(button)
                    } else {
                        pressed[slot]?.remove(button)
                    }
                    onButton(slot, button, isDown)
                }
            }
            "axis" -> {
                if (isSlotSaboteur(slot)) return
                val stick = json.optString("s")
                val rawX = json.optDouble("x", 0.0).toFloat()
                val rawY = json.optDouble("y", 0.0).toFloat()
                val x = if (rawX.isFinite()) rawX.coerceIn(-1f, 1f) else 0f
                val y = if (rawY.isFinite()) rawY.coerceIn(-1f, 1f) else 0f
                if (stick.equals("L", ignoreCase = true) || stick.equals("R", ignoreCase = true)) {
                    onAxis(slot, stick.uppercase(), x, y)
                }
            }
            "sab_trigger" -> {
                val typeId = json.optString("type", "").trim()
                if (typeId.isNotBlank() && isSlotSaboteur(slot)) {
                    onSabotageTrigger?.invoke(slot + 1, typeId)
                }
            }
            "menu" -> {
                Log.d(TAG, "Mensaje de menú recibido de jugador ${slot + 1}")
                onMenu(slot)
            }
            "cam_frame" -> {
                if (!_cameraRequested.value) return
                val rawImg = json.optString("img", "")
                if (rawImg.isNotBlank()) {
                    scheduleCameraFrameDecode(slot + 1, rawImg)
                }
            }
            "cam_state" -> {
                val active = json.optBoolean("active", false)
                if (!active) {
                    removeCameraFrame(slot + 1)
                }
            }
            "cam_prank" -> {
                val prankId = json.optString("prank", "").trim()
                if (prankId.isNotBlank()) {
                    val senderPlayer = slot + 1
                    val handler = onCameraPrank
                    if (handler != null) {
                        handler(senderPlayer, prankId)
                    } else {
                        val otherCam = _cameraFrames.value.keys.firstOrNull { it != senderPlayer }
                        triggerLocalCameraPrank(otherCam ?: senderPlayer, prankId)
                    }
                }
            }
            "ping" -> {
                // Keep-alive; lastSeenMs already refreshed on remote clients
            }
        }
    }

    private fun scheduleCameraFrameDecode(playerNum: Int, rawData: String) {
        val b64 = rawData.substringAfter("base64,", rawData).trim()
        if (b64.length !in 64..160_000) return

        onLocalCameraFrameBase64?.invoke(playerNum, b64)
        pendingCameraBase64[playerNum] = b64
        val flag = decodingPlayer.getOrPut(playerNum) { AtomicBoolean(false) }
        if (!flag.compareAndSet(false, true)) return

        decodeScope.launch {
            try {
                while (true) {
                    val nextB64 = pendingCameraBase64.remove(playerNum) ?: break
                    if (!_cameraRequested.value) {
                        pendingCameraBase64.remove(playerNum)
                        break
                    }
                    val bytes = runCatching { Base64.decode(nextB64, Base64.DEFAULT) }.getOrNull() ?: continue
                    if (bytes.size !in 32..120_000) continue
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull() ?: continue
                    if (bmp.width > 0 && bmp.height > 0 && _cameraRequested.value) {
                        val imageBmp = bmp.asImageBitmap()
                        _cameraFrames.value = _cameraFrames.value + (playerNum to imageBmp)
                    }
                }
            } finally {
                flag.set(false)
                if (pendingCameraBase64.containsKey(playerNum) && _cameraRequested.value) {
                    val retrigger = pendingCameraBase64.remove(playerNum)
                    if (retrigger != null) scheduleCameraFrameDecode(playerNum, retrigger)
                }
            }
        }
    }

    private fun removeCameraFrame(playerNum: Int) {
        pendingCameraBase64.remove(playerNum)
        if (_cameraFrames.value.containsKey(playerNum)) {
            _cameraFrames.value = _cameraFrames.value - playerNum
        }
    }

    fun triggerLocalCameraPrank(targetPlayer: Int, prankId: String) {
        val cleanPrank = prankId.trim()
        if (cleanPrank.isBlank()) return
        val id = localPrankSeq++
        _localCameraPrank.value = CameraPrankEvent(id = id, targetSlot = targetPlayer, prankId = cleanPrank)
        localPrankClearJob?.cancel()
        localPrankClearJob = ioScope.launch {
            delay(CameraPrankCatalog.PRANK_DURATION_MS)
            if (_localCameraPrank.value?.id == id) {
                _localCameraPrank.value = null
            }
        }
    }

    fun setCameraPreference(enabled: Boolean) {
        cameraSettingEnabled = enabled
        updateEffectiveCameraState()
    }

    fun setInGameplay(active: Boolean) {
        inGameplay = active
        updateEffectiveCameraState()
    }

    private fun updateEffectiveCameraState() {
        val shouldRequest = cameraSettingEnabled && inGameplay
        val changed = _cameraRequested.value != shouldRequest
        _cameraRequested.value = shouldRequest
        if (!shouldRequest) {
            pendingCameraBase64.clear()
            _cameraFrames.value = emptyMap()
        }
        if (changed) {
            Log.d(TAG, "Estado de cámara en partida cambiado a: $shouldRequest")
            broadcastCameraState(shouldRequest)
        }
    }

    private fun sendCameraStateToLocalSlot(slot: Int, enabled: Boolean) {
        val session = sessions[slot] ?: return
        ioScope.launch {
            runCatching { session.send(Frame.Text("""{"t":"cam","on":$enabled}""")) }
        }
    }

    fun broadcastCameraState(enabled: Boolean = _cameraRequested.value) {
        sessions.keys.forEach { slot -> sendCameraStateToLocalSlot(slot, enabled) }
        realtimeRelay.sendBroadcast(
            JSONObject().apply {
                put("t", "cam")
                put("on", enabled)
            }
        )
    }

    private fun isSlotSaboteur(slot: Int, state: SabotagePadState = sabotageState): Boolean {
        return state.active && (slot >= 1 || state.includeSlotZero)
    }

    private fun sabotageJsonForSlot(slot: Int, state: SabotagePadState = sabotageState): JSONObject {
        val enabled = isSlotSaboteur(slot, state)
        return JSONObject().apply {
            put("t", "sab")
            put("on", enabled)
            put("rem", state.remaining.coerceAtLeast(0))
            put("max", state.max.coerceAtLeast(1))
            put("busy", state.busy)
            put("act", state.activeTypeId)
        }
    }

    private fun sendSabotageStateToSlot(slot: Int, state: SabotagePadState = sabotageState) {
        val payload = sabotageJsonForSlot(slot, state)
        if (isSlotSaboteur(slot, state)) {
            pressed.remove(slot)?.forEach { btn ->
                onButton(slot, btn, false)
            }
            onAxis(slot, "L", 0f, 0f)
            onAxis(slot, "R", 0f, 0f)
        }
        sessions[slot]?.let { session ->
            val txt = payload.toString()
            ioScope.launch {
                runCatching { session.send(Frame.Text(txt)) }
                    .onFailure { Log.w(TAG, "Error sending sabotage state to slot $slot", it) }
            }
        }
        remoteClients[slot]?.let { client ->
            val rtPayload = JSONObject(payload.toString()).apply {
                put("cid", client.cid)
            }
            realtimeRelay.sendBroadcast(rtPayload)
        }
    }

    fun setSabotagePadState(newState: SabotagePadState) {
        val prev = sabotageState
        sabotageState = newState
        if (prev == newState && !newState.active) return
        val allSlots = (sessions.keys + remoteClients.keys).toSet()
        allSlots.forEach { slot ->
            val wasSab = isSlotSaboteur(slot, prev)
            val isSab = isSlotSaboteur(slot, newState)
            if (wasSab || isSab) {
                sendSabotageStateToSlot(slot, newState)
            }
        }
    }

    fun setSystem(system: String) {
        val resolved = InputBridge.resolveSystemId(system)
        val changed = currentSystem.value != resolved
        currentSystem.value = resolved
        if (changed) {
            Log.d(TAG, "Sistema de mando cambiado a: $resolved. Notificando a móviles...")
        }
        broadcastSkin(resolved)
    }

    fun sendSkin(slot: Int, system: String) {
        val resolved = InputBridge.resolveSystemId(system)
        sessions[slot]?.let { session ->
            ioScope.launch {
                runCatching { session.send(Frame.Text("""{"t":"skin","sys":"$resolved"}""")) }
                    .onFailure { Log.w(TAG, "Error sending skin '$resolved' to slot $slot", it) }
            }
        }
        remoteClients[slot]?.let { client ->
            realtimeRelay.sendBroadcast(
                JSONObject().apply {
                    put("t", "skin")
                    put("cid", client.cid)
                    put("sys", resolved)
                }
            )
        }
    }

    fun broadcastSkin(system: String = currentSystem.value) {
        val resolved = InputBridge.resolveSystemId(system)
        val allSlots = (sessions.keys + remoteClients.keys).toSet()
        allSlots.forEach { slot ->
            if (manualSkinPlayers[slot] != true) {
                sendSkin(slot, resolved)
            }
        }
    }

    fun simulateButton(player: Int, button: String, down: Boolean) {
        onButton(player, button, down)
    }

    fun sendRumble(player: Int, durationMs: Int = 180, strong: Boolean = false) {
        sessions[player]?.let { session ->
            ioScope.launch {
                runCatching { session.send(Frame.Text("""{"t":"rumble","ms":$durationMs,"strong":$strong}""")) }
                    .onFailure { Log.w(TAG, "Error sending rumble to player $player", it) }
            }
        }
        remoteClients[player]?.let { client ->
            realtimeRelay.sendBroadcast(
                JSONObject().apply {
                    put("t", "rumble")
                    put("cid", client.cid)
                    put("ms", durationMs)
                    put("strong", strong)
                }
            )
        }
    }

    fun sendRumbleToAll(durationMs: Int = 250, strong: Boolean = true) {
        (sessions.keys + remoteClients.keys).toSet().forEach { slot ->
            sendRumble(slot, durationMs, strong)
        }
    }

    fun restart() {
        stop()
        start()
    }

    fun getPadUrl(context: Context, customIp: String? = null): String {
        val ip = customIp?.takeIf { it.isNotBlank() } ?: NetworkUtils.getLocalIpAddress(context) ?: "192.168.1.100"
        val sysParam = InputBridge.resolveSystemId(currentSystem.value)
        val port = _activePort.value
        return "http://$ip:$port/pad?sys=$sysParam"
    }

    fun getOnlinePadUrl(baseUrl: String = DEFAULT_ONLINE_PAD_URL): String {
        val trimmed = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_ONLINE_PAD_URL }
        val normalizedBase = if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            if (trimmed.startsWith("http://", ignoreCase = true)) {
                "https://" + trimmed.removePrefix("http://")
            } else trimmed
        } else {
            "https://$trimmed"
        }
        val sep = if (normalizedBase.contains('?')) '&' else '?'
        val sysParam = InputBridge.resolveSystemId(currentSystem.value)
        return "${normalizedBase}${sep}room=${_roomCode.value}&sys=$sysParam"
    }

    @Synchronized
    fun stop() {
        try {
            reaperJob?.cancel()
            reaperJob = null
            realtimeRelay.stop()
            engine?.stop(500, 1000)
            engine = null
            sessions.clear()
            remoteClients.clear()
            pressed.clear()
            manualSkinPlayers.clear()
            pendingCameraBase64.clear()
            _cameraFrames.value = emptyMap()
            _connectedPlayers.value = emptySet()
            _isServerRunning.value = false
            Log.d(TAG, "PadServer detenido")
        } catch (e: Exception) {
            Log.w(TAG, "Error deteniendo PadServer", e)
        }
    }
}
