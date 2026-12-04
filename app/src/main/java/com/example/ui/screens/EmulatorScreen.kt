package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.view.KeyEvent
import android.view.PixelCopy
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.camera.MobileFrontCameraEffect
import com.example.data.CoreManager
import com.example.data.RomManager
import com.example.data.SabotagePadState
import com.example.model.getGameInfo
import com.example.multiplayer.MatchRole
import com.example.multiplayer.OnlineTurnMatchManager
import com.example.multiplayer.Smb3StateParser
import com.example.sabotage.ActiveSabotageEvent
import com.example.sabotage.SabotageFinalResult
import com.example.sabotage.SabotageOverlay
import com.example.sabotage.SabotageScoring
import com.example.sabotage.SabotageType
import com.example.speedrun.SpeedrunManager
import com.example.speedrun.SpeedrunOverlay
import com.example.ui.components.CameraPrankAvatarEffect
import com.example.ui.components.CameraPrankCatalog
import com.example.ui.components.CameraPrankEvent
import com.example.ui.components.CameraPrankModalOverlay
import com.example.ui.theme.BgDark
import com.example.ui.theme.LineBorder
import com.example.ui.theme.NunitoFontFamily
import kotlinx.coroutines.channels.Channel
import com.example.ui.theme.PanelDark
import com.example.ui.theme.PressStart2PFontFamily
import com.example.ui.theme.RetroBlack
import com.example.ui.theme.RetroBlue
import com.example.ui.theme.RetroGreen
import com.example.ui.theme.RetroRed
import com.example.ui.theme.RetroWhite
import com.example.ui.theme.RetroYellow
import com.example.ui.theme.TextDim
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ShaderConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "NativeEmulatorScreen"

private val SUPPORTED_GAMEPAD_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_BUTTON_A,
    KeyEvent.KEYCODE_BUTTON_B,
    KeyEvent.KEYCODE_BUTTON_C,
    KeyEvent.KEYCODE_BUTTON_X,
    KeyEvent.KEYCODE_BUTTON_Y,
    KeyEvent.KEYCODE_BUTTON_Z,
    KeyEvent.KEYCODE_BUTTON_L1,
    KeyEvent.KEYCODE_BUTTON_R1,
    KeyEvent.KEYCODE_BUTTON_L2,
    KeyEvent.KEYCODE_BUTTON_R2,
    KeyEvent.KEYCODE_BUTTON_THUMBL,
    KeyEvent.KEYCODE_BUTTON_THUMBR,
    KeyEvent.KEYCODE_BUTTON_START,
    KeyEvent.KEYCODE_BUTTON_SELECT,
    KeyEvent.KEYCODE_BUTTON_MODE,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER
)

private fun mapGamepadKeyCode(keyCode: Int): Int {
    return when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
        KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
        KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
        KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> KeyEvent.KEYCODE_BUTTON_B
        else -> keyCode
    }
}

@Composable
fun EmulatorScreen(
    gameTitle: String,
    initialGameInfo: com.example.model.GameInfo? = null,
    isSpeedrunMode: Boolean = false,
    isSabotageMode: Boolean = false,
    cameraEnabled: Boolean = false,
    onSetCameraEnabled: (Boolean) -> Unit = {},
    onSabotageResultVisibleChanged: (Boolean) -> Unit = {},
    onOpenConnectPads: () -> Unit = {},
    onExitEmulator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val gameInfo = remember(gameTitle, initialGameInfo) {
        initialGameInfo ?: getGameInfo(gameTitle, "")
    }
    val focusRequester = remember { FocusRequester() }
    val padServer = com.example.MainActivity.padServerInstance
    val cameraFrames by padServer?.cameraFrames?.collectAsStateWithLifecycle(emptyMap())
        ?: remember { mutableStateOf(emptyMap()) }
    val connectedPlayers by padServer?.connectedPlayers?.collectAsStateWithLifecycle(emptySet())
        ?: remember { mutableStateOf(emptySet()) }
    val localCameraPrank by padServer?.localCameraPrank?.collectAsStateWithLifecycle(null)
        ?: remember { mutableStateOf<CameraPrankEvent?>(null) }
    var localSoloPrank by remember { mutableStateOf<CameraPrankEvent?>(null) }
    var localSoloPrankSeq by remember { mutableLongStateOf(1L) }

    val onlineMatchState by OnlineTurnMatchManager.state.collectAsStateWithLifecycle()
    val isOnlineTurnMatch = onlineMatchState.isInMatch
    val isMyOnlineTurn = onlineMatchState.isMyTurn
    val activeOnlinePort = if (isOnlineTurnMatch) onlineMatchState.mySlot else 0
    val activeCameraPrank = if (isOnlineTurnMatch) onlineMatchState.activeCameraPrank else (localCameraPrank ?: localSoloPrank)

    LaunchedEffect(onlineMatchState.activeCameraPrank?.id) {
        val prank = onlineMatchState.activeCameraPrank ?: return@LaunchedEffect
        val myCamSlot = if (onlineMatchState.role == MatchRole.HOST_MARIO) 1 else 2
        if (onlineMatchState.isInMatch && prank.targetSlot == myCamSlot) {
            padServer?.sendRumbleToAll(durationMs = 200, strong = true)
        }
    }

    var currentRomFile by remember(gameInfo) { mutableStateOf(RomManager.getRomFile(context, gameInfo)) }
    var isRomReady by remember { mutableStateOf(RomManager.isRomDownloaded(context, gameInfo)) }
    var downloadProgress by remember { mutableStateOf(if (isRomReady) 100f else 0f) }
    var downloadError by remember { mutableStateOf<String?>(null) }

    var corePath by remember { mutableStateOf<String?>(null) }
    var isCoreReady by remember { mutableStateOf(false) }
    var coreError by remember { mutableStateOf<String?>(null) }

    val isTvDevice = remember(context) {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        val isTelevisionMode = uiModeManager?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
        val hasTouchScreen = context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
        isTelevisionMode || hasLeanback || !hasTouchScreen
    }
    val hasDeviceCamera = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
    var hasCameraPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingEnableCameraAfterPerm by remember { mutableStateOf(false) }
    var askedCameraPermOnEntry by remember { mutableStateOf(false) }
    var localDeviceCameraFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted && pendingEnableCameraAfterPerm) {
            onSetCameraEnabled(true)
        }
        pendingEnableCameraAfterPerm = false
    }

    var isEmulatorLoading by remember { mutableStateOf(true) }
    var retroViewInstance by remember { mutableStateOf<GLRetroView?>(null) }
    var showTouchControls by remember { mutableStateOf(!isTvDevice) }
    var isTopBarVisible by remember { mutableStateOf(true) }
    var showPrankModal by remember { mutableStateOf(false) }
    var retryCount by remember { mutableStateOf(0) }
    var activeCoreName by remember(gameInfo.system) {
        mutableStateOf(CoreManager.getCoreNameForSystem(gameInfo.system, context))
    }
    val coreName = activeCoreName

    fun handleToggleCameraClick() {
        if (cameraEnabled) {
            onSetCameraEnabled(false)
            localDeviceCameraFrame = null
        } else {
            if (!isTvDevice && hasDeviceCamera && !hasCameraPermission) {
                pendingEnableCameraAfterPerm = true
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            } else {
                onSetCameraEnabled(true)
            }
        }
    }

    fun fireCameraPrank(prankId: String) {
        if (isOnlineTurnMatch) {
            OnlineTurnMatchManager.sendCameraPrank(prankId)
        } else {
            val otherCamSlot = cameraFrames.keys.firstOrNull { it != 1 }
            val targetSlot = otherCamSlot ?: 1
            if (padServer != null) {
                padServer.triggerLocalCameraPrank(targetSlot, prankId)
            } else {
                val id = localSoloPrankSeq++
                val ev = CameraPrankEvent(id = id, targetSlot = targetSlot, prankId = prankId)
                localSoloPrank = ev
                coroutineScope.launch {
                    delay(CameraPrankCatalog.PRANK_DURATION_MS)
                    if (localSoloPrank?.id == id) {
                        localSoloPrank = null
                    }
                }
            }
        }
    }

    LaunchedEffect(cameraEnabled, isTvDevice, hasDeviceCamera, hasCameraPermission) {
        if (cameraEnabled && !isTvDevice && hasDeviceCamera && !hasCameraPermission && !askedCameraPermOnEntry) {
            askedCameraPermOnEntry = true
            pendingEnableCameraAfterPerm = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    MobileFrontCameraEffect(
        enabled = cameraEnabled && !isTvDevice && hasDeviceCamera && hasCameraPermission && isRomReady && isCoreReady && !isEmulatorLoading,
        onFrameCaptured = { imgBmp, b64 ->
            localDeviceCameraFrame = imgBmp
            if (isOnlineTurnMatch) {
                OnlineTurnMatchManager.pushLocalCameraFrame(b64)
            }
        },
        onStopped = {
            localDeviceCameraFrame = null
        }
    )

    // Scoped lifecycle for GLRetroView so RenderLifecycleObserver never leaks on Activity lifecycle
    // and AudioTrack / Oboe is cleanly stopped via ON_PAUSE before LibretroDroid.destroy() runs.
    val retroHolder = remember {
        object {
            var registry: LifecycleRegistry? = null
            var parentObserver: LifecycleEventObserver? = null
            var destroyed = AtomicBoolean(false)
        }
    }

    fun cleanupRetroView(view: GLRetroView?) {
        val targetView = view ?: retroViewInstance
        if (!retroHolder.destroyed.compareAndSet(false, true)) return

        if (targetView != null && com.example.MainActivity.activeRetroView === targetView) {
            com.example.MainActivity.activeRetroView = null
        }
        if (retroViewInstance === targetView) {
            retroViewInstance = null
        }

        try {
            retroHolder.parentObserver?.let { observer ->
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
            retroHolder.parentObserver = null
        } catch (e: Exception) {
            Log.w(TAG, "Error removing parent lifecycle observer", e)
        }

        try {
            targetView?.audioEnabled = false
        } catch (e: Exception) {
            Log.w(TAG, "Error muting audio before teardown", e)
        }

        var destroyedOnGlThread = false
        if (targetView != null) {
            val isResumed = retroHolder.registry?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
            val hasValidSurface = try {
                targetView.isAttachedToWindow && targetView.holder?.surface?.isValid == true
            } catch (_: Exception) {
                false
            }
            if (isResumed && hasValidSurface) {
                try {
                    targetView.renderMode = android.opengl.GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    val latch = java.util.concurrent.CountDownLatch(1)
                    val completed = AtomicBoolean(false)
                    targetView.queueEvent {
                        try {
                            runCatching {
                                GLRetroView::class.java
                                    .getDeclaredField("isEmulationReady")
                                    .apply { isAccessible = true }
                                    .setBoolean(targetView, false)
                            }
                            targetView.onDestroy()
                            completed.set(true)
                        } catch (e: Exception) {
                            Log.w(TAG, "Error destroying retro view on GLThread", e)
                        } finally {
                            latch.countDown()
                        }
                    }
                    latch.await(1000, java.util.concurrent.TimeUnit.MILLISECONDS)
                    destroyedOnGlThread = completed.get()
                } catch (e: Exception) {
                    Log.w(TAG, "Error dispatching destroy to GLThread", e)
                }
            }
        }

        if (destroyedOnGlThread) {
            try {
                targetView?.onPause()
            } catch (e: Exception) {
                Log.w(TAG, "Error pausing GLSurfaceView after GLThread destroy", e)
            }
            retroHolder.registry = null
        } else {
            try {
                retroHolder.registry?.let { reg ->
                    if (reg.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        reg.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                    }
                    if (reg.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        reg.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                    }
                    if (reg.currentState.isAtLeast(Lifecycle.State.CREATED)) {
                        reg.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
                    }
                }
                retroHolder.registry = null
            } catch (e: Exception) {
                Log.w(TAG, "Error stepping scoped retro lifecycle down", e)
            }

            try {
                targetView?.onDestroy()
            } catch (e: Exception) {
                Log.w(TAG, "Error destroying retro view", e)
            }
        }
    }

    BackHandler {
        if (showPrankModal) {
            showPrankModal = false
        } else {
            onExitEmulator()
        }
    }

    // Auto-focus container for gamepad and TV remote navigation
    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    // Sync mobile gamepad skin (nes / snes / ps1) with the active game's emulator
    LaunchedEffect(gameInfo.system) {
        val resolvedSys = com.example.data.InputBridge.resolveSystemId(gameInfo.system)
        com.example.MainActivity.padServerInstance?.setSystem(resolvedSys)
    }


    // Step 1: Ensure ROM is downloaded
    LaunchedEffect(gameInfo, retryCount) {
        if (!isRomReady) {
            downloadError = null
            val result = RomManager.downloadRom(context, gameInfo) { p ->
                downloadProgress = p
            }
            if (result.isSuccess) {
                currentRomFile = result.getOrNull() ?: RomManager.getRomFile(context, gameInfo)
                isRomReady = true
            } else {
                downloadError = result.exceptionOrNull()?.message ?: "Error al descargar la ROM"
            }
        } else {
            currentRomFile = RomManager.getRomFile(context, gameInfo)
        }
    }

    // Step 2: Ensure BIOS (for Arcade NeoGeo/PGM etc.) and locate/extract native Libretro core (.so)
    LaunchedEffect(isRomReady, gameInfo.system, activeCoreName) {
        if (isRomReady) {
            isCoreReady = false
            RomManager.ensureBiosIfNeeded(context, gameInfo)
            val path = CoreManager.ensureCore(context, gameInfo.system, overrideCoreName = activeCoreName)
            if (path != null && File(path).exists()) {
                corePath = path
                isCoreReady = true
                Log.d(TAG, "Native core ready at: $path for ${gameInfo.system} (core=$activeCoreName)")
            } else {
                val fallback = CoreManager.getFallbackCoreName(gameInfo.system, activeCoreName)
                if (fallback != null) {
                    Log.w(TAG, "Core $activeCoreName unavailable, switching to fallback $fallback")
                    activeCoreName = fallback
                } else {
                    coreError = "No se encontró el core nativo ($activeCoreName) para esta arquitectura de dispositivo."
                    Log.e(TAG, "Core path not found for ${gameInfo.system}")
                }
            }
        }
    }

    DisposableEffect(Unit) {
        OnlineTurnMatchManager.notifyLocalInGame(true)
        onDispose {
            OnlineTurnMatchManager.onApplyRemoteTurnState = null
            OnlineTurnMatchManager.notifyLocalInGame(false)
            cleanupRetroView(retroViewInstance)
        }
    }

    fun sendNativeInput(keyCode: Int, isDown: Boolean) {
        val retroView = retroViewInstance ?: return
        val match = OnlineTurnMatchManager.state.value
        if (match.isInMatch && !match.isMyTurn && isDown) return
        val targetPort = if (match.isInMatch) match.mySlot else 0
        val action = if (isDown) 0 else 1 // 0 = DOWN, 1 = UP in LibretroDroid
        val padKey = mapGamepadKeyCode(keyCode)
        retroView.sendKeyEvent(action, padKey, targetPort)
    }

    var isApplyingHandoff by remember { mutableStateOf(false) }
    var hasEnteredSmb3Gameplay by remember { mutableStateOf(false) }
    var manualPassTrigger by remember { mutableIntStateOf(0) }

    // =========================================================================
    // Sabotage Challenge Mode State ("Modo Sabotajes" - SMB3 Crowd Control)
    // =========================================================================
    var sabotageRunId by remember(isSabotageMode) { mutableIntStateOf(0) }
    var activeSabotage by remember(isSabotageMode, sabotageRunId) { mutableStateOf<ActiveSabotageEvent?>(null) }
    var nextSabotageWarningSec by remember(isSabotageMode, sabotageRunId) { mutableStateOf<Int?>(null) }
    var sabotageElapsedMs by remember(isSabotageMode, sabotageRunId) { mutableLongStateOf(0L) }
    var sabotagesSurvived by remember(isSabotageMode, sabotageRunId) { mutableIntStateOf(0) }
    var sabotageLives by remember(isSabotageMode, sabotageRunId) { mutableIntStateOf(4) }
    var sabotageMaxLives by remember(isSabotageMode, sabotageRunId) { mutableIntStateOf(4) }
    var sabotageLivesLost by remember(isSabotageMode, sabotageRunId) { mutableIntStateOf(0) }
    var sabotageWorld by remember(isSabotageMode, sabotageRunId) { mutableIntStateOf(1) }
    var sabotageGameScoreDelta by remember(isSabotageMode, sabotageRunId) { mutableIntStateOf(0) }
    var sabotageHasStartedGameplay by remember(isSabotageMode, sabotageRunId) { mutableStateOf(false) }
    var sabotageResult by remember(isSabotageMode, sabotageRunId) { mutableStateOf<SabotageFinalResult?>(null) }
    var sabotageMirrorBitmap by remember(isSabotageMode, sabotageRunId) { mutableStateOf<ImageBitmap?>(null) }
    var sabotageAmmoRemaining by remember(isSabotageMode, sabotageRunId) {
        mutableIntStateOf(SabotageType.MAX_PLAYER_SABOTAGES)
    }
    val remoteSabotageChannel = remember(isSabotageMode, sabotageRunId) {
        Channel<SabotageType>(Channel.RENDEZVOUS)
    }
    var manualFinishSabotage by remember(isSabotageMode, sabotageRunId) { mutableIntStateOf(0) }
    var sabotageEventSeq by remember { mutableLongStateOf(1L) }

    val includeSlotZeroAsSaboteur = !isTvDevice && showTouchControls
    val hasHumanSaboteur = isSabotageMode && connectedPlayers.any { playerNum ->
        playerNum >= 2 || includeSlotZeroAsSaboteur
    }
    val sabotagePadActive = isSabotageMode &&
        !isEmulatorLoading &&
        isRomReady &&
        isCoreReady &&
        downloadError == null &&
        coreError == null &&
        sabotageResult == null

    LaunchedEffect(sabotageResult != null) {
        onSabotageResultVisibleChanged(sabotageResult != null)
    }

    LaunchedEffect(isSabotageMode, sabotageRunId, padServer) {
        if (!isSabotageMode || padServer == null) {
            padServer?.onSabotageTrigger = null
            return@LaunchedEffect
        }
        padServer.onSabotageTrigger = { _, typeId ->
            val parsed = SabotageType.fromId(typeId)
            if (parsed != null) {
                remoteSabotageChannel.trySend(parsed)
            }
        }
    }

    LaunchedEffect(
        sabotagePadActive,
        sabotageAmmoRemaining,
        activeSabotage?.id,
        includeSlotZeroAsSaboteur,
        connectedPlayers
    ) {
        padServer?.setSabotagePadState(
            SabotagePadState(
                active = sabotagePadActive,
                remaining = sabotageAmmoRemaining,
                max = SabotageType.MAX_PLAYER_SABOTAGES,
                busy = activeSabotage != null,
                activeTypeId = activeSabotage?.type?.id ?: "",
                includeSlotZero = includeSlotZeroAsSaboteur
            )
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            onSabotageResultVisibleChanged(false)
            padServer?.onSabotageTrigger = null
            padServer?.setSabotagePadState(SabotagePadState())
        }
    }

    fun completeSabotageChallenge(isVictory: Boolean) {
        if (sabotageResult != null) return
        activeSabotage = null
        nextSabotageWarningSec = null
        sabotageMirrorBitmap = null
        sabotageResult = SabotageScoring.calculateAndSaveResult(
            context = context,
            elapsedMs = sabotageElapsedMs,
            sabotagesSurvived = sabotagesSurvived,
            livesLost = sabotageLivesLost,
            gameScoreGained = sabotageGameScoreDelta,
            world = sabotageWorld,
            isVictory = isVictory
        )
    }

    fun applyRemoteTurnStateBytes(stateBytes: ByteArray) {
        val retro = retroViewInstance ?: return
        coroutineScope.launch(Dispatchers.Default) {
            isApplyingHandoff = true
            val ok = runCatching { retro.unserializeState(stateBytes) }
                .onFailure { Log.e(TAG, "Error unserializing incoming turn state", it) }
                .getOrDefault(false)
            Log.d(TAG, "Applied incoming SMB3 turn state ok=$ok (${stateBytes.size}B)")
            delay(200)
            withContext(Dispatchers.Main) {
                hasEnteredSmb3Gameplay = true
                runCatching {
                    retro.frameSpeed = 1
                    retro.audioEnabled = true
                }
                isApplyingHandoff = false
            }
        }
    }

    // Bind incoming save-state handoff listener & flush any buffered handoff once RetroView is ready
    LaunchedEffect(retroViewInstance, isRomReady, isCoreReady, isEmulatorLoading, isOnlineTurnMatch) {
        if (!isOnlineTurnMatch) {
            OnlineTurnMatchManager.onApplyRemoteTurnState = null
            return@LaunchedEffect
        }
        val retro = retroViewInstance
        if (retro != null && isRomReady && isCoreReady && !isEmulatorLoading) {
            OnlineTurnMatchManager.onApplyRemoteTurnState = { bytes, _, _ ->
                applyRemoteTurnStateBytes(bytes)
            }
            val buffered = OnlineTurnMatchManager.pendingIncomingTurnState
            if (buffered != null) {
                OnlineTurnMatchManager.pendingIncomingTurnState = null
                applyRemoteTurnStateBytes(buffered.first)
            }
        }
    }

    // Pause & mute waiting house emulator while spectating active house, or while Sabotage results show
    LaunchedEffect(retroViewInstance, isEmulatorLoading, isOnlineTurnMatch, isMyOnlineTurn, isApplyingHandoff, isSabotageMode, sabotageResult) {
        val retro = retroViewInstance ?: return@LaunchedEffect
        if (isEmulatorLoading) return@LaunchedEffect
        if (isOnlineTurnMatch) {
            val shouldRun = isMyOnlineTurn && !isApplyingHandoff
            runCatching {
                retro.frameSpeed = if (shouldRun) 1 else 0
                retro.audioEnabled = shouldRun
            }
        } else if (isSabotageMode && sabotageResult != null) {
            runCatching {
                retro.frameSpeed = 0
                retro.audioEnabled = false
            }
        } else {
            runCatching {
                retro.frameSpeed = 1
                retro.audioEnabled = true
            }
        }
    }

    // Sabotage clock ticker
    LaunchedEffect(isSabotageMode, sabotageRunId, isEmulatorLoading, sabotageResult == null) {
        if (!isSabotageMode || isEmulatorLoading || sabotageResult != null) return@LaunchedEffect
        val startWallMs = System.currentTimeMillis()
        while (sabotageResult == null) {
            sabotageElapsedMs = System.currentTimeMillis() - startWallMs
            delay(500)
        }
    }

    // Sabotage SMB3 RAM telemetry + Goal Card / Game Over auto-detector
    LaunchedEffect(isSabotageMode, sabotageRunId, isEmulatorLoading, retroViewInstance, sabotageResult == null) {
        if (!isSabotageMode || isEmulatorLoading || sabotageResult != null) return@LaunchedEffect
        val retro = retroViewInstance ?: return@LaunchedEffect
        delay(800)

        var startScore: Int? = null
        var prevLives: Int? = null
        var sawActiveTimer = false
        var timerZeroTicks = 0
        var gameOverTicks = 0

        while (sabotageResult == null) {
            // Avoid Libretro core-mutex stalls while an active sabotage distortion is running
            if (activeSabotage != null) {
                delay(200)
                continue
            }
            val bytes = withContext(Dispatchers.Default) {
                runCatching { retro.serializeState() }.getOrNull()
            }
            if (bytes != null && bytes.isNotEmpty()) {
                val snap = Smb3StateParser.parseSmb3Snapshot(bytes)
                if (snap != null) {
                    sabotageWorld = snap.world
                    if (!sabotageHasStartedGameplay && (snap.marioLives > 0 || snap.levelTimer > 0)) {
                        sabotageHasStartedGameplay = true
                        prevLives = snap.marioLives
                        sabotageMaxLives = snap.marioLives.coerceIn(3, 4)
                        startScore = snap.score
                    }
                    if (sabotageHasStartedGameplay) {
                        sabotageLives = snap.marioLives
                        if (snap.marioLives > sabotageMaxLives) {
                            sabotageMaxLives = snap.marioLives.coerceIn(3, 4)
                        }
                        if (prevLives != null && snap.marioLives < prevLives!!) {
                            sabotageLivesLost += (prevLives!! - snap.marioLives)
                        }
                        prevLives = snap.marioLives

                        if (startScore == null) startScore = snap.score
                        val scoreDelta = (snap.score - (startScore ?: 0)).coerceAtLeast(0)
                        sabotageGameScoreDelta = scoreDelta

                        if (snap.levelTimer >= 40) {
                            sawActiveTimer = true
                            timerZeroTicks = 0
                        } else if (sawActiveTimer && snap.levelTimer == 0 && snap.marioLives > 0 && scoreDelta > 0) {
                            timerZeroTicks++
                            if (timerZeroTicks >= 2) {
                                completeSabotageChallenge(isVictory = true)
                                break
                            }
                        }

                        if (snap.marioLives == 0) {
                            gameOverTicks++
                            if (gameOverTicks >= 2) {
                                completeSabotageChallenge(isVictory = false)
                                break
                            }
                        } else {
                            gameOverTicks = 0
                        }
                    }
                }
            }
            delay(750)
        }
    }

    // Random Sabotage Director Loop (ONLY automatic when playing solo; pauses when human saboteur pad is connected)
    LaunchedEffect(isSabotageMode, sabotageRunId, isEmulatorLoading, retroViewInstance, sabotageResult == null, hasHumanSaboteur) {
        if (!isSabotageMode || isEmulatorLoading || retroViewInstance == null || sabotageResult != null) {
            nextSabotageWarningSec = null
            return@LaunchedEffect
        }
        if (hasHumanSaboteur) {
            nextSabotageWarningSec = null
            return@LaunchedEffect
        }
        delay(5500)
        var lastType: SabotageType? = null
        val allTypes = SabotageType.entries

        while (sabotageResult == null && !hasHumanSaboteur) {
            while (activeSabotage != null && sabotageResult == null) {
                delay(250)
            }
            if (sabotageResult != null || hasHumanSaboteur) break

            val picked = allTypes.filter { it != lastType }.ifEmpty { allTypes }.random()
            lastType = picked

            // 2-second visual warning before chaos strikes
            nextSabotageWarningSec = 2
            delay(1000)
            if (sabotageResult != null || hasHumanSaboteur) {
                nextSabotageWarningSec = null
                break
            }
            if (activeSabotage == null) {
                nextSabotageWarningSec = 1
                delay(1000)
            }
            nextSabotageWarningSec = null
            if (sabotageResult != null || hasHumanSaboteur) break

            if (activeSabotage == null) {
                sabotageEventSeq++
                val evId = sabotageEventSeq
                val ev = ActiveSabotageEvent(
                    id = evId,
                    type = picked,
                    startedAtMs = System.currentTimeMillis()
                )
                activeSabotage = ev
                if (picked == SabotageType.EARTHQUAKE) {
                    padServer?.sendRumbleToAll(durationMs = 450, strong = true)
                } else {
                    padServer?.sendRumbleToAll(durationMs = 150, strong = false)
                }

                val steps = 10
                val stepMs = (ev.durationMs / steps).coerceAtLeast(100L)
                for (i in 0 until steps) {
                    delay(stepMs)
                    if (sabotageResult != null || activeSabotage?.id != evId) break
                    if (picked == SabotageType.EARTHQUAKE && i % 3 == 2) {
                        padServer?.sendRumbleToAll(durationMs = 300, strong = true)
                    }
                }

                if (sabotageResult == null && activeSabotage?.id == evId) {
                    activeSabotage = null
                    sabotageMirrorBitmap = null
                    sabotagesSurvived++
                }
            }

            val restMs = Random.nextLong(6500L, 10000L)
            delay(restMs)
        }
    }

    // Remote Saboteur Controller Trigger Collector (P2+ mobile pad with 5 charges)
    LaunchedEffect(isSabotageMode, sabotageRunId, isEmulatorLoading, retroViewInstance, remoteSabotageChannel) {
        if (!isSabotageMode || isEmulatorLoading || retroViewInstance == null) return@LaunchedEffect
        for (picked in remoteSabotageChannel) {
            if (sabotageResult != null || isEmulatorLoading || activeSabotage != null || sabotageAmmoRemaining <= 0) {
                continue
            }
            sabotageAmmoRemaining = (sabotageAmmoRemaining - 1).coerceAtLeast(0)
            nextSabotageWarningSec = null
            sabotageEventSeq++
            val evId = sabotageEventSeq
            val ev = ActiveSabotageEvent(
                id = evId,
                type = picked,
                startedAtMs = System.currentTimeMillis()
            )
            activeSabotage = ev
            if (picked == SabotageType.EARTHQUAKE) {
                padServer?.sendRumbleToAll(durationMs = 450, strong = true)
            } else {
                padServer?.sendRumbleToAll(durationMs = 160, strong = false)
            }

            val steps = 10
            val stepMs = (ev.durationMs / steps).coerceAtLeast(100L)
            for (i in 0 until steps) {
                delay(stepMs)
                if (sabotageResult != null || activeSabotage?.id != evId) break
                if (picked == SabotageType.EARTHQUAKE && i % 3 == 2) {
                    padServer?.sendRumbleToAll(durationMs = 300, strong = true)
                }
            }

            if (sabotageResult == null && activeSabotage?.id == evId) {
                activeSabotage = null
                sabotageMirrorBitmap = null
                sabotagesSurvived++
            }
        }
    }

    // Manual "META (L1/R1)" Completion Trigger
    LaunchedEffect(manualFinishSabotage) {
        if (manualFinishSabotage > 0 && isSabotageMode && sabotageResult == null) {
            completeSabotageChallenge(isVictory = true)
        }
    }

    // Native hardware SurfaceView shake for EARTHQUAKE (zero PixelCopy, zero audio stutter)
    val isEarthquakeActive = isSabotageMode && sabotageResult == null && activeSabotage?.type == SabotageType.EARTHQUAKE
    LaunchedEffect(isEarthquakeActive, activeSabotage?.id, retroViewInstance) {
        val retro = retroViewInstance ?: return@LaunchedEffect
        if (!isEarthquakeActive) {
            retro.translationX = 0f
            retro.translationY = 0f
            return@LaunchedEffect
        }
        val startNs = System.nanoTime()
        try {
            while (sabotageResult == null && activeSabotage?.type == SabotageType.EARTHQUAKE) {
                withFrameNanos { frameNs ->
                    val t = (frameNs - startNs) / 1_000_000_000f
                    retro.translationX = sin(t * 42f) * 16f
                    retro.translationY = cos(t * 58f) * 11f
                }
            }
        } finally {
            retro.translationX = 0f
            retro.translationY = 0f
        }
    }

    // Triple-buffered 240p PixelCopy Mirror on dedicated HandlerThread ONLY for optical sabotages
    // (UPSIDE_DOWN, MIRROR_WORLD, GRAYSCALE_CRT) so GLThread & audio never starve
    val activeNeedsMirror = isSabotageMode && sabotageResult == null && (activeSabotage?.type?.needsPixelMirror == true)
    LaunchedEffect(activeNeedsMirror, activeSabotage?.id, retroViewInstance) {
        if (!activeNeedsMirror) {
            sabotageMirrorBitmap = null
            return@LaunchedEffect
        }
        val retro = retroViewInstance ?: return@LaunchedEffect
        var curW = retro.width
        var curH = retro.height
        while ((curW <= 0 || curH <= 0) && sabotageResult == null && activeSabotage?.type?.needsPixelMirror == true) {
            delay(40)
            curW = retro.width
            curH = retro.height
        }
        if (curW <= 0 || curH <= 0) return@LaunchedEffect

        // Cap at 428x240 (~400 KB vs 3.7 MB at 720p): higher than native NES 256x240 & ~9-12x faster
        val downScale = minOf(1f, 428f / curW.toFloat(), 240f / curH.toFloat())
        val capW = (curW * downScale).roundToInt().coerceAtLeast(2)
        val capH = (curH * downScale).roundToInt().coerceAtLeast(2)
        val pool = Array(3) { Bitmap.createBitmap(capW, capH, Bitmap.Config.ARGB_8888) }
        val copyThread = HandlerThread("SabotagePixelCopy").apply { start() }
        val copyHandler = Handler(copyThread.looper)
        var ringIdx = 0
        try {
            while (sabotageResult == null && activeSabotage?.type?.needsPixelMirror == true) {
                val t0 = SystemClock.uptimeMillis()
                val target = pool[ringIdx]
                val copyOk = if (retro.isAttachedToWindow && retro.width > 0 && retro.height > 0 && retro.holder?.surface?.isValid == true) {
                    suspendCancellableCoroutine { cont ->
                        val handled = AtomicBoolean(false)
                        runCatching {
                            PixelCopy.request(
                                retro,
                                target,
                                { result ->
                                    if (handled.compareAndSet(false, true) && cont.isActive) {
                                        cont.resume(result == PixelCopy.SUCCESS)
                                    }
                                },
                                copyHandler
                            )
                        }.onFailure {
                            if (handled.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(false)
                            }
                        }
                    }
                } else {
                    false
                }
                if (copyOk) {
                    runCatching { target.prepareToDraw() }
                    sabotageMirrorBitmap = target.asImageBitmap()
                    ringIdx = (ringIdx + 1) % pool.size
                }
                val elapsed = SystemClock.uptimeMillis() - t0
                delay((32L - elapsed).coerceAtLeast(18L))
            }
        } finally {
            withContext(NonCancellable) {
                sabotageMirrorBitmap = null
                runCatching { copyThread.quitSafely() }
                delay(100)
                pool.forEach { bmp -> runCatching { bmp.recycle() } }
            }
        }
    }

    // Manual "PASAR TURNO" handoff
    LaunchedEffect(manualPassTrigger) {
        if (manualPassTrigger <= 0) return@LaunchedEffect
        val retro = retroViewInstance ?: return@LaunchedEffect
        val curMatch = OnlineTurnMatchManager.state.value
        if (!curMatch.isInMatch || !curMatch.isMyTurn || isEmulatorLoading) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val bytes = runCatching { retro.serializeState() }.getOrNull() ?: return@withContext
            val snap = Smb3StateParser.parseSmb3Snapshot(bytes)
            val nextTurn = if (curMatch.mySlot == 0) 1 else 0
            OnlineTurnMatchManager.sendTurnHandoff(bytes, nextTurn, snap)
        }
    }

    // Active-turn SMB3 NES RAM polling ($0726 currentPlayer, $0727 world, $0736/$0737 lives)
    LaunchedEffect(isOnlineTurnMatch, isMyOnlineTurn, onlineMatchState.turnNumber, isEmulatorLoading, retroViewInstance, isApplyingHandoff) {
        if (!isOnlineTurnMatch || !isMyOnlineTurn || isEmulatorLoading || isApplyingHandoff) return@LaunchedEffect
        val retro = retroViewInstance ?: return@LaunchedEffect
        delay(650)
        var consecutiveSwitchPolls = 0
        while (true) {
            val cur = OnlineTurnMatchManager.state.value
            if (!cur.isInMatch || !cur.isMyTurn) break

            val bytes = withContext(Dispatchers.Default) {
                runCatching { retro.serializeState() }.getOrNull()
            }
            if (bytes != null && bytes.isNotEmpty()) {
                val snap = Smb3StateParser.parseSmb3Snapshot(bytes)
                if (snap != null) {
                    OnlineTurnMatchManager.publishHud(snap)
                    if (!hasEnteredSmb3Gameplay && (snap.marioLives > 0 || snap.luigiLives > 0 || snap.world > 1 || snap.currentPlayer == 1)) {
                        hasEnteredSmb3Gameplay = true
                    }
                    if (hasEnteredSmb3Gameplay && snap.currentPlayer != cur.mySlot) {
                        consecutiveSwitchPolls++
                        if (consecutiveSwitchPolls >= 2) {
                            OnlineTurnMatchManager.sendTurnHandoff(bytes, snap.currentPlayer, snap)
                            break
                        }
                    } else {
                        consecutiveSwitchPolls = 0
                    }
                }
            }
            delay(480)
        }
    }

    // Active-turn PixelCopy TV screen broadcast (~10 fps 320x240 JPEG) to waiting spectator TV
    LaunchedEffect(isOnlineTurnMatch, isMyOnlineTurn, onlineMatchState.peerConnected, isEmulatorLoading, retroViewInstance, isApplyingHandoff) {
        if (!isOnlineTurnMatch || !isMyOnlineTurn || !onlineMatchState.peerConnected || isEmulatorLoading || isApplyingHandoff) {
            return@LaunchedEffect
        }
        val retro = retroViewInstance ?: return@LaunchedEffect
        val mainHandler = Handler(Looper.getMainLooper())
        val captureBmp = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val outStream = ByteArrayOutputStream(16_384)
        try {
            while (true) {
                val cur = OnlineTurnMatchManager.state.value
                if (!cur.isInMatch || !cur.isMyTurn || !cur.peerConnected) break

                val copyOk = if (retro.isAttachedToWindow && retro.width > 0 && retro.height > 0 && retro.holder?.surface?.isValid == true) {
                    suspendCancellableCoroutine { cont ->
                        val handled = AtomicBoolean(false)
                        runCatching {
                            PixelCopy.request(
                                retro,
                                captureBmp,
                                { result ->
                                    if (handled.compareAndSet(false, true) && cont.isActive) {
                                        cont.resume(result == PixelCopy.SUCCESS)
                                    }
                                },
                                mainHandler
                            )
                        }.onFailure {
                            if (handled.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(false)
                            }
                        }
                    }
                } else {
                    false
                }

                if (copyOk) {
                    val b64 = withContext(Dispatchers.Default) {
                        outStream.reset()
                        captureBmp.compress(Bitmap.CompressFormat.JPEG, 42, outStream)
                        Base64.encodeToString(outStream.toByteArray(), Base64.NO_WRAP)
                    }
                    OnlineTurnMatchManager.pushActiveTvFrame(b64)
                }
                delay(100)
            }
        } finally {
            runCatching { captureBmp.recycle() }
        }
    }

    // Speedrunner direct-to-level logic: auto restore saved state or enter 1-1 immediately
    LaunchedEffect(isSpeedrunMode, isRomReady, isCoreReady, isEmulatorLoading) {
        if (isSpeedrunMode && isRomReady && isCoreReady && !isEmulatorLoading) {
            val retro = retroViewInstance ?: return@LaunchedEffect
            delay(400)
            val restored = SpeedrunManager.loadStateIntoRetroView(context, retro)
            if (!restored) {
                // Auto enter World 1-1 by pressing START so Mario enters directly without waiting
                delay(800)
                sendNativeInput(KeyEvent.KEYCODE_BUTTON_START, true)
                delay(120)
                sendNativeInput(KeyEvent.KEYCODE_BUTTON_START, false)
            }
        }
    }

    fun handleKeyEvent(nativeEvent: KeyEvent): Boolean {
        val isDown = nativeEvent.action == KeyEvent.ACTION_DOWN
        val keyCode = nativeEvent.keyCode

        // Back button navigation handled separately
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (isDown) {
                if (showPrankModal) showPrankModal = false else onExitEmulator()
            }
            return true
        }
        if (showPrankModal) {
            if (isDown && (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_ESCAPE)) {
                showPrankModal = false
            }
            return true
        }

        // Let Sabotage Result Overlay handle D-pad / A / Enter navigation cleanly
        if (isSabotageMode && sabotageResult != null) {
            return false
        }

        // L1 / R1 shortcut finishes the Sabotage level challenge immediately
        if (isSabotageMode && isDown && nativeEvent.repeatCount == 0 &&
            (keyCode == KeyEvent.KEYCODE_BUTTON_R1 || keyCode == KeyEvent.KEYCODE_BUTTON_L1)
        ) {
            manualFinishSabotage++
            return true
        }

        val curMatch = OnlineTurnMatchManager.state.value
        if (curMatch.isInMatch && !curMatch.isMyTurn && isDown) {
            return true
        }

        if (SUPPORTED_GAMEPAD_KEYS.contains(keyCode)) {
            sendNativeInput(keyCode, isDown)
            return true
        }

        val retroView = retroViewInstance ?: return false
        return if (isDown) retroView.onKeyDown(keyCode, nativeEvent) else retroView.onKeyUp(keyCode, nativeEvent)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { event ->
                handleKeyEvent(event.nativeKeyEvent)
            }
            .testTag("native_retro_emulator_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // =================================================================
            // Top Retro Arcade OSD Bar (Collapsible & horizontally scrollable on mobile)
            // =================================================================
            AnimatedVisibility(
                visible = !isSpeedrunMode && !isSabotageMode && isTopBarVisible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PanelDark)
                        .border(width = 1.5.dp, color = RetroYellow, shape = RectangleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("emulator_top_osd_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Game Title & optional TV Native Core Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.widthIn(max = if (isTvDevice) 280.dp else 130.dp)
                    ) {
                        Text(
                            text = "▶ ${gameInfo.title.uppercase()}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = if (isTvDevice) 11.sp else 9.sp,
                                color = RetroYellow
                            )
                        )
                        if (isTvDevice) {
                            Box(
                                modifier = Modifier
                                    .background(RetroGreen.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp))
                                    .border(1.dp, RetroGreen, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "⚡ NATIVO C++: ${coreName.uppercase()}",
                                    maxLines = 1,
                                    style = TextStyle(
                                        fontFamily = PressStart2PFontFamily,
                                        fontSize = 7.sp,
                                        color = RetroGreen
                                    )
                                )
                            }
                        }
                    }

                    // Scrollable Action Strip so ALL buttons stay comfortably tappable on any mobile width
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .testTag("emulator_top_actions_scroll")
                    ) {
                        TopBarActionButton(
                            label = "MANDOS",
                            icon = Icons.Default.SportsEsports,
                            accentColor = RetroGreen,
                            isActive = false,
                            activeFillColor = RetroGreen.copy(alpha = 0.22f),
                            alwaysTinted = true,
                            onClick = onOpenConnectPads,
                            modifier = Modifier.testTag("btn_osd_connect_pads")
                        )

                        if (!isTvDevice) {
                            TopBarActionButton(
                                label = if (showTouchControls) "TÁCTIL ON" else "TÁCTIL",
                                icon = Icons.Rounded.TouchApp,
                                accentColor = if (showTouchControls) RetroBlue else TextDim,
                                isActive = showTouchControls,
                                activeFillColor = RetroBlue.copy(alpha = 0.25f),
                                onClick = { showTouchControls = !showTouchControls },
                                modifier = Modifier.testTag("btn_toggle_touch_controls")
                            )
                        }

                        TopBarActionButton(
                            label = if (cameraEnabled) "CAM ON" else "CÁMARA",
                            icon = if (cameraEnabled) Icons.Default.Videocam else Icons.Rounded.VideocamOff,
                            accentColor = if (cameraEnabled) Color(0xFF22D3EE) else TextDim,
                            isActive = cameraEnabled,
                            activeFillColor = Color(0x3806B6D4),
                            onClick = { handleToggleCameraClick() },
                            modifier = Modifier.testTag("btn_toggle_camera_osd")
                        )

                        TopBarActionButton(
                            label = "BROMAS",
                            icon = Icons.Rounded.Mood,
                            accentColor = RetroYellow,
                            isActive = showPrankModal,
                            activeFillColor = RetroYellow.copy(alpha = 0.25f),
                            alwaysTinted = true,
                            onClick = { showPrankModal = true },
                            modifier = Modifier.testTag("btn_open_prank_modal")
                        )

                        TopBarActionButton(
                            label = "RESET",
                            icon = Icons.Default.Refresh,
                            accentColor = RetroYellow,
                            isActive = false,
                            activeFillColor = BgDark,
                            onClick = { retroViewInstance?.reset() },
                            modifier = Modifier.testTag("btn_reset_native_core")
                        )

                        TopBarActionButton(
                            label = "OCULTAR",
                            icon = Icons.Rounded.KeyboardArrowUp,
                            accentColor = Color(0xFFCBD5E1),
                            isActive = false,
                            activeFillColor = Color(0x22FFFFFF),
                            onClick = { isTopBarVisible = false },
                            modifier = Modifier.testTag("btn_hide_top_bar")
                        )

                        TopBarActionButton(
                            label = "SALIR",
                            icon = Icons.Default.Close,
                            accentColor = RetroRed,
                            isActive = true,
                            activeFillColor = RetroRed.copy(alpha = 0.22f),
                            alwaysTinted = true,
                            onClick = onExitEmulator,
                            modifier = Modifier.testTag("btn_exit_native_emulator")
                        )
                    }
                }
            }

            // =================================================================
            // Native C++ Libretro OpenGL Screen (GLRetroView)
            // =================================================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (isRomReady && isCoreReady && corePath != null) {
                    androidx.compose.runtime.key(corePath, currentRomFile.absolutePath, retryCount) {
                    AndroidView(
                        factory = { ctx ->
                            val systemDir = File(ctx.filesDir, "system").apply { if (!exists()) mkdirs() }
                            val savesDir = File(ctx.filesDir, "saves").apply { if (!exists()) mkdirs() }

                            val viewData = GLRetroViewData(ctx).apply {
                                coreFilePath = corePath
                                gameFilePath = currentRomFile.absolutePath
                                systemDirectory = systemDir.absolutePath
                                savesDirectory = savesDir.absolutePath
                                shader = ShaderConfig.Sharp
                                // Disable aggressive Oboe LowLatency AAudio mode to prevent AudioTrack
                                // crashes and buffer underruns on Android emulators and TV boxes.
                                preferLowLatencyAudio = false
                                when {
                                    coreName == "pcsx_rearmed" -> {
                                        variables = arrayOf(
                                            com.swordfish.libretrodroid.Variable("pcsx_rearmed_vibration", "enabled", "")
                                        )
                                    }
                                    coreName == "ppsspp" -> {
                                        variables = arrayOf(
                                            com.swordfish.libretrodroid.Variable("ppsspp_backend", "OpenGL", ""),
                                            com.swordfish.libretrodroid.Variable("ppsspp_cpu_core", "JIT", ""),
                                            com.swordfish.libretrodroid.Variable("ppsspp_fast_memory", "enabled", ""),
                                            com.swordfish.libretrodroid.Variable("ppsspp_threaded_rendering", "disabled", ""),
                                            com.swordfish.libretrodroid.Variable("ppsspp_auto_frameskip", "disabled", "")
                                        )
                                    }
                                    coreName == "flycast" -> {
                                        variables = arrayOf(
                                            com.swordfish.libretrodroid.Variable("reicast_threaded_rendering", "disabled", ""),
                                            com.swordfish.libretrodroid.Variable("reicast_hle_bios", "enabled", ""),
                                            com.swordfish.libretrodroid.Variable("reicast_digital_triggers", "enabled", "")
                                        )
                                    }
                                    coreName.startsWith("mupen64plus") -> {
                                        variables = arrayOf(
                                            com.swordfish.libretrodroid.Variable("mupen64plus-cpucore", "dynamic_recompiler", ""),
                                            com.swordfish.libretrodroid.Variable("mupen64plus-rdp-plugin", "gliden64", ""),
                                            com.swordfish.libretrodroid.Variable("mupen64plus-rsp-plugin", "hle", ""),
                                            com.swordfish.libretrodroid.Variable("mupen64plus-ThreadedRenderer", "False", ""),
                                            com.swordfish.libretrodroid.Variable("mupen64plus-43screensize", "640x480", ""),
                                            com.swordfish.libretrodroid.Variable("mupen64plus-pak1", "memory", "")
                                        )
                                    }
                                }
                            }

                            retroHolder.destroyed = AtomicBoolean(false)
                            lateinit var registry: LifecycleRegistry
                            val scopedOwner = object : LifecycleOwner {
                                override val lifecycle: Lifecycle
                                    get() = registry
                            }
                            registry = LifecycleRegistry(scopedOwner).apply {
                                handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
                            }
                            retroHolder.registry = registry

                            GLRetroView(ctx, viewData).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                isFocusable = true
                                isFocusableInTouchMode = true
                                onCreate(scopedOwner)
                                retroViewInstance = this
                                com.example.MainActivity.activeRetroView = this

                                // Sync scoped lifecycle state to parent Activity lifecycle
                                val parentState = lifecycleOwner.lifecycle.currentState
                                if (parentState.isAtLeast(Lifecycle.State.STARTED)) {
                                    registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                                }
                                if (parentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                    registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
                                }
                                val forwarder = LifecycleEventObserver { _, event ->
                                    if (!retroHolder.destroyed.get()) {
                                        when (event) {
                                            Lifecycle.Event.ON_START,
                                            Lifecycle.Event.ON_RESUME,
                                            Lifecycle.Event.ON_PAUSE,
                                            Lifecycle.Event.ON_STOP -> {
                                                try {
                                                    registry.handleLifecycleEvent(event)
                                                } catch (_: Exception) {}
                                            }
                                            else -> Unit
                                        }
                                    }
                                }
                                retroHolder.parentObserver = forwarder
                                lifecycleOwner.lifecycle.addObserver(forwarder)

                                // Listen to render events to dismiss loading indicator and configure PS1 DualShock
                                var dualShockConfigured = false
                                coroutineScope.launch {
                                    getGLRetroEvents()
                                        .catch { e -> Log.w(TAG, "Event flow exception", e) }
                                        .collect {
                                            isEmulatorLoading = false
                                            if (coreName == "pcsx_rearmed" && !dualShockConfigured) {
                                                dualShockConfigured = true
                                                try {
                                                    val controllers = getControllers()
                                                    controllers.forEachIndexed { port, portControllers ->
                                                        if (port < 4 && portControllers.isNotEmpty()) {
                                                            val dualShock = portControllers.firstOrNull {
                                                                it.description?.contains("dualshock", ignoreCase = true) == true
                                                            } ?: portControllers.firstOrNull {
                                                                it.description?.contains("analog", ignoreCase = true) == true
                                                            }
                                                            if (dualShock != null) {
                                                                setControllerType(port, dualShock.id)
                                                                Log.d(TAG, "PS1 port $port configured to ${dualShock.description} (id=${dualShock.id})")
                                                            }
                                                        }
                                                    }
                                                } catch (e: Exception) {
                                                    Log.w(TAG, "Failed configuring PS1 DualShock controller type", e)
                                                }
                                            }
                                        }
                                }

                                // Listen to core rumble events (death, impacts, explosions) and send to mobile gamepad
                                coroutineScope.launch {
                                    getRumbleEvents()
                                        .catch { e -> Log.w(TAG, "Rumble flow exception", e) }
                                        .collect { rEvent: com.swordfish.libretrodroid.RumbleEvent ->
                                            val peak = maxOf(rEvent.strengthStrong, rEvent.strengthWeak)
                                            if (peak < 0.05f) {
                                                com.example.MainActivity.padServerInstance?.sendRumble(
                                                    player = rEvent.port,
                                                    durationMs = 0,
                                                    strong = false
                                                )
                                            } else {
                                                val isStrong = rEvent.strengthStrong > 0.35f
                                                val ms = (70 + (peak.coerceIn(0f, 1f) * 280f)).toInt()
                                                com.example.MainActivity.padServerInstance?.sendRumble(
                                                    player = rEvent.port,
                                                    durationMs = ms,
                                                    strong = isStrong
                                                )
                                            }
                                        }
                                }

                                // Listen for errors and auto-fallback for N64 / Arcade if another core is available
                                coroutineScope.launch {
                                    getGLRetroErrors()
                                        .catch { e -> Log.e(TAG, "Error flow exception", e) }
                                        .collect { errCode ->
                                            Log.e(TAG, "Libretro core error ($coreName): $errCode (${currentRomFile.name}, ${currentRomFile.length()} bytes)")
                                            val fallback = CoreManager.getFallbackCoreName(gameInfo.system, coreName)
                                            if (fallback != null) {
                                                Log.w(TAG, "Falling back from $coreName to $fallback after error #$errCode")
                                                cleanupRetroView(this@apply)
                                                isEmulatorLoading = true
                                                activeCoreName = fallback
                                            } else {
                                                coreError = "Error nativo Libretro #$errCode ($coreName) al cargar ${currentRomFile.name} (${currentRomFile.length() / 1024} KB)"
                                                isEmulatorLoading = false
                                            }
                                        }
                                }

                                // Auto dismiss loading after 1.5s fallback
                                coroutineScope.launch {
                                    delay(1500)
                                    isEmulatorLoading = false
                                }
                            }
                        },
                        onRelease = { view ->
                            cleanupRetroView(view)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    }
                }

                // Error overlay if ROM or Core failed
                if (downloadError != null || coreError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.95f))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "⚠ ERROR AL INICIAR",
                                style = TextStyle(
                                    fontFamily = PressStart2PFontFamily,
                                    fontSize = 13.sp,
                                    color = RetroRed
                                )
                            )
                            Text(
                                text = downloadError ?: coreError ?: "Error desconocido",
                                style = TextStyle(
                                    fontFamily = NunitoFontFamily,
                                    fontSize = 14.sp,
                                    color = RetroWhite,
                                    textAlign = TextAlign.Center
                                )
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .border(1.dp, RetroYellow, RoundedCornerShape(4.dp))
                                        .background(PanelDark)
                                        .clickable {
                                            RomManager.deleteRom(context, gameInfo)
                                            downloadError = null
                                            coreError = null
                                            activeCoreName = CoreManager.getCoreNameForSystem(gameInfo.system, context)
                                            isRomReady = false
                                            isCoreReady = false
                                            isEmulatorLoading = true
                                            retryCount++
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("btn_repair_rom")
                                ) {
                                    Text(
                                        text = "REPARAR ROM ↺",
                                        style = TextStyle(
                                            fontFamily = PressStart2PFontFamily,
                                            fontSize = 9.sp,
                                            color = RetroYellow
                                        )
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .border(1.dp, RetroRed, RoundedCornerShape(4.dp))
                                        .clickable { onExitEmulator() }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("btn_return_from_error")
                                ) {
                                    Text(
                                        text = "VOLVER ✕",
                                        style = TextStyle(
                                            fontFamily = PressStart2PFontFamily,
                                            fontSize = 9.sp,
                                            color = RetroRed
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Loading overlay while downloading ROM or initializing native Libretro core
                if ((!isRomReady && downloadError == null) || (isEmulatorLoading && coreError == null && downloadError == null)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(color = RetroYellow)
                            Text(
                                text = if (!isRomReady) "DESCARGANDO ROM REAL..." else if (!isCoreReady) "PREPARANDO MOTOR NATIVO..." else "INICIANDO MOTOR NATIVO C++...",
                                style = TextStyle(
                                    fontFamily = PressStart2PFontFamily,
                                    fontSize = 11.sp,
                                    color = RetroYellow
                                )
                            )
                            Text(
                                text = if (!isRomReady)
                                    "Descargando ${gameInfo.romFileName} (${downloadProgress.toInt()}%)"
                                else
                                    "Cargando ${gameInfo.romFileName} en ${coreName.uppercase()}",
                                style = TextStyle(
                                    fontFamily = NunitoFontFamily,
                                    fontSize = 13.sp,
                                    color = TextDim
                                )
                            )
                        }
                    }
                }

                // =============================================================
                // On-Screen Touch Gamepad Overlay (Hidden on TV)
                // =============================================================
                if (!isTvDevice && showTouchControls && !isEmulatorLoading && isRomReady && isCoreReady) {
                    val isMultiButton = coreName != "fceumm" && coreName != "mednafen_ngp"
                    val isN64 = coreName.startsWith("mupen64plus") || coreName == "parallel_n64"
                    val hasAnalogDpad = isN64 || coreName == "ppsspp" || coreName == "flycast"
                    val hasTriggers = coreName == "pcsx_rearmed" || coreName == "flycast"
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        if (isMultiButton) {
                            Row(
                                modifier = Modifier.align(Alignment.TopStart),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PillButton(
                                    label = "L",
                                    onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_L1, true) },
                                    onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_L1, false) }
                                )
                                if (hasTriggers) {
                                    PillButton(
                                        label = "L2",
                                        onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_L2, true) },
                                        onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_L2, false) }
                                    )
                                }
                                if (isN64) {
                                    PillButton(
                                        label = "Z",
                                        onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_L2, true) },
                                        onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_L2, false) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.align(Alignment.TopEnd),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (hasTriggers) {
                                    PillButton(
                                        label = "R2",
                                        onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_R2, true) },
                                        onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_R2, false) }
                                    )
                                }
                                PillButton(
                                    label = "R",
                                    onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_R1, true) },
                                    onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_R1, false) }
                                )
                            }
                        }

                        // Left: Virtual D-Pad
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .size(150.dp)
                        ) {
                            // UP
                            TouchButton(
                                text = "▲",
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .size(46.dp),
                                onDown = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_UP, true)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, 0f, -1f, activeOnlinePort)
                                },
                                onUp = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_UP, false)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f, activeOnlinePort)
                                }
                            )
                            // DOWN
                            TouchButton(
                                text = "▼",
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .size(46.dp),
                                onDown = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_DOWN, true)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, 0f, 1f, activeOnlinePort)
                                },
                                onUp = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_DOWN, false)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f, activeOnlinePort)
                                }
                            )
                            // LEFT
                            TouchButton(
                                text = "◀",
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(46.dp),
                                onDown = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_LEFT, true)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, -1f, 0f, activeOnlinePort)
                                },
                                onUp = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_LEFT, false)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f, activeOnlinePort)
                                }
                            )
                            // RIGHT
                            TouchButton(
                                text = "▶",
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(46.dp),
                                onDown = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_RIGHT, true)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, 1f, 0f, activeOnlinePort)
                                },
                                onUp = {
                                    sendNativeInput(KeyEvent.KEYCODE_DPAD_RIGHT, false)
                                    if (hasAnalogDpad) retroViewInstance?.sendMotionEvent(com.swordfish.libretrodroid.LibretroDroid.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f, activeOnlinePort)
                                }
                            )
                        }

                        // Center: SELECT & START
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            PillButton(
                                label = if (coreName == "fbneo" || coreName == "mame2003_plus") "COIN" else "SELECT",
                                onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_SELECT, true) },
                                onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_SELECT, false) }
                            )
                            PillButton(
                                label = "START",
                                onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_START, true) },
                                onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_START, false) }
                            )
                        }

                        // Right: Action Buttons (A, B, X, Y)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(150.dp)
                        ) {
                            // A button (East)
                            TouchButton(
                                text = "A",
                                color = RetroRed,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(48.dp),
                                onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_A, true) },
                                onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_A, false) }
                            )

                            // B button (South)
                            TouchButton(
                                text = "B",
                                color = RetroYellow,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .size(48.dp),
                                onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_B, true) },
                                onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_B, false) }
                            )

                            // X button (North) - For SNES / PS1 / Arcade / N64
                            if (isMultiButton) {
                                TouchButton(
                                    text = "X",
                                    color = RetroBlue,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .size(48.dp),
                                    onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_X, true) },
                                    onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_X, false) }
                                )
                            }

                            // Y button (West) - For SNES / PS1 / Arcade / N64
                            if (isMultiButton) {
                                TouchButton(
                                    text = "Y",
                                    color = RetroGreen,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .size(48.dp),
                                    onDown = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_Y, true) },
                                    onUp = { sendNativeInput(KeyEvent.KEYCODE_BUTTON_Y, false) }
                                )
                            }
                        }
                    }
                }

                // =============================================================
                // Two-House Online Spectator Video Layer & Turn Status Strip
                // =============================================================
                if (isOnlineTurnMatch && !isMyOnlineTurn) {
                    val specFrame = onlineMatchState.spectatorFrame
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .testTag("online_spectator_viewport")
                    ) {
                        if (specFrame != null) {
                            Image(
                                bitmap = specFrame,
                                contentDescription = "Retransmisión de partida en directo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xD90B101B))
                                    .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 24.dp, vertical = 18.dp)
                            ) {
                                CircularProgressIndicator(color = Color(0xFF38BDF8))
                                Text(
                                    text = "VIENDO EN DIRECTO A ${if (onlineMatchState.activeTurn == 0) "MARIO (CASA 1)" else "LUIGI (CASA 2)"}",
                                    style = TextStyle(
                                        fontFamily = PressStart2PFontFamily,
                                        fontSize = 11.sp,
                                        color = RetroWhite
                                    )
                                )
                                Text(
                                    text = "Tu consola recibirá el Save State exacto en cuanto cambie el turno.",
                                    style = TextStyle(
                                        fontFamily = NunitoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = TextDim
                                    )
                                )
                            }
                        }
                    }
                }

                if (isOnlineTurnMatch) {
                    val activeCharName = if (onlineMatchState.activeTurn == 0) "MARIO" else "LUIGI"
                    val myTurnBg = if (isMyOnlineTurn) Color(0xE614532D) else Color(0xE61E293B)
                    val myTurnBorder = if (isMyOnlineTurn) Color(0xFF4ADE80) else Color(0xFF38BDF8)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(myTurnBg)
                            .border(1.5.dp, myTurnBorder, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("online_turn_hud_bar")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (onlineMatchState.peerConnected) Color(0xFF4ADE80) else Color(0xFFFACC15))
                        )
                        Text(
                            text = if (isMyOnlineTurn) "TU TURNO ($activeCharName)" else "VIENDO A $activeCharName",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                        )
                        Text(
                            text = "· SALA ${onlineMatchState.matchCode}",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color(0xFFCBD5E1)
                            )
                        )
                        Text(
                            text = "· M${onlineMatchState.world} · M:${onlineMatchState.marioLives}♥ L:${onlineMatchState.luigiLives}♥",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                color = Color(0xFFFACC15)
                            )
                        )
                        if (isMyOnlineTurn) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                                    .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                    .clickable { manualPassTrigger++ }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                    .testTag("btn_pass_online_turn")
                            ) {
                                Text(
                                    text = "PASAR TURNO",
                                    style = TextStyle(
                                        fontFamily = NunitoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = Color.White
                                    )
                                )
                            }
                        }
                    }
                }

                // =============================================================
                // Lateral Circular Live Camera Bubbles (Does not obscure gameplay)
                // =============================================================
                val mergedCameraFrames: Map<Int, ImageBitmap> = if (isOnlineTurnMatch) {
                    buildMap {
                        val myCamSlot = if (onlineMatchState.role == MatchRole.HOST_MARIO) 1 else 2
                        (localDeviceCameraFrame ?: cameraFrames[1])?.let { localCam ->
                            put(myCamSlot, localCam)
                        }
                        onlineMatchState.remoteCameraFrames.forEach { (slot, bmp) ->
                            put(slot, bmp)
                        }
                    }
                } else {
                    buildMap {
                        putAll(cameraFrames)
                        localDeviceCameraFrame?.let { put(1, it) }
                    }
                }
                val visibleCameraSlots = remember(mergedCameraFrames.keys, activeCameraPrank) {
                    buildSet {
                        addAll(mergedCameraFrames.keys)
                        activeCameraPrank?.let { add(it.targetSlot) }
                    }.sorted()
                }
                val showCameraLayer = if (isOnlineTurnMatch) {
                    (cameraEnabled || visibleCameraSlots.isNotEmpty())
                } else {
                    (cameraEnabled || visibleCameraSlots.isNotEmpty()) &&
                        isRomReady &&
                        isCoreReady &&
                        !isEmulatorLoading
                }

                if (showCameraLayer) {
                    if (visibleCameraSlots.isNotEmpty()) {
                        val rightPlayers = visibleCameraSlots.take(2)
                        val leftPlayers = visibleCameraSlots.drop(2).take(2)

                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 16.dp)
                                .testTag("live_camera_overlay_right")
                        ) {
                            rightPlayers.forEach { playerNum ->
                                val frameBmp = mergedCameraFrames[playerNum]
                                val prankForSlot = activeCameraPrank?.takeIf { it.targetSlot == playerNum }
                                if (frameBmp != null || prankForSlot != null) {
                                    LivePlayerCameraBubble(
                                        playerNum = playerNum,
                                        bitmap = frameBmp,
                                        bubbleSizeDp = if (visibleCameraSlots.size == 1) 112 else 88,
                                        labelOverride = if (isOnlineTurnMatch) {
                                            if (playerNum == 1) "MARIO · C1" else "LUIGI · C2"
                                        } else null,
                                        activePrank = prankForSlot
                                    )
                                }
                            }
                        }

                        if (leftPlayers.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = 16.dp)
                                    .testTag("live_camera_overlay_left")
                            ) {
                                leftPlayers.forEach { playerNum ->
                                    val frameBmp = mergedCameraFrames[playerNum]
                                    val prankForSlot = activeCameraPrank?.takeIf { it.targetSlot == playerNum }
                                    if (frameBmp != null || prankForSlot != null) {
                                        LivePlayerCameraBubble(
                                            playerNum = playerNum,
                                            bitmap = frameBmp,
                                            bubbleSizeDp = 88,
                                            labelOverride = if (isOnlineTurnMatch) {
                                                if (playerNum == 1) "MARIO · C1" else "LUIGI · C2"
                                            } else null,
                                            activePrank = prankForSlot
                                        )
                                    }
                                }
                            }
                        }
                    } else if (cameraEnabled && connectedPlayers.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .clip(CircleShape)
                                .background(Color(0xBB0B101B))
                                .border(1.dp, Color(0x663FE06A), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("live_camera_waiting_pill")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = "Esperando cámara",
                                tint = RetroYellow,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "CAM P${connectedPlayers.min()} EN ESPERA",
                                style = TextStyle(
                                    fontFamily = NunitoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    color = RetroWhite
                                )
                            )
                        }
                    }
                }

                // Floating handle to bring the top bar back when hidden
                if (!isSpeedrunMode && !isSabotageMode && !isTopBarVisible) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                            .clip(CircleShape)
                            .background(Color(0xB80B101B))
                            .border(1.5.dp, RetroYellow.copy(alpha = 0.7f), CircleShape)
                            .clickable { isTopBarVisible = true }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("btn_show_top_bar")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Mostrar barra superior",
                            tint = RetroYellow,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "BARRA",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                color = RetroWhite
                            )
                        )
                    }
                }

                if (showPrankModal) {
                    CameraPrankModalOverlay(
                        isOnlineMatch = isOnlineTurnMatch,
                        hasOtherPlayerCamera = mergedCameraFrames.keys.any { it != 1 },
                        cameraEnabled = cameraEnabled,
                        onEnableCamera = {
                            if (!cameraEnabled) {
                                handleToggleCameraClick()
                            }
                        },
                        onSelectPrank = { prankId ->
                            fireCameraPrank(prankId)
                        },
                        onDismiss = {
                            showPrankModal = false
                        }
                    )
                }
            }
        }

        // Speedrunner Overlay HUD (matches user screenshot & specs)
        if (isSpeedrunMode) {
            SpeedrunOverlay(
                initialAttempt = remember { SpeedrunManager.getAttempts(context) },
                hasSavedState = remember { SpeedrunManager.hasSavedState(context) },
                onSaveCurrentState = {
                    val retro = retroViewInstance
                    if (retro != null) {
                        SpeedrunManager.saveStateFromRetroView(context, retro)
                    } else false
                },
                onRestartRun = {
                    coroutineScope.launch {
                        val retro = retroViewInstance ?: return@launch
                        val restored = SpeedrunManager.loadStateIntoRetroView(context, retro)
                        if (!restored) {
                            retro.reset()
                            delay(500)
                            sendNativeInput(KeyEvent.KEYCODE_BUTTON_START, true)
                            delay(100)
                            sendNativeInput(KeyEvent.KEYCODE_BUTTON_START, false)
                        }
                    }
                },
                onAbandon = {
                    onExitEmulator()
                }
            )
        }

        // Sabotage Challenge Mode Overlay ("Modo Sabotajes")
        if (isSabotageMode && !isEmulatorLoading && isRomReady && isCoreReady && downloadError == null && coreError == null) {
            SabotageOverlay(
                activeSabotage = activeSabotage,
                mirrorBitmap = sabotageMirrorBitmap,
                nextWarningSeconds = nextSabotageWarningSec,
                elapsedMs = sabotageElapsedMs,
                sabotagesSurvived = sabotagesSurvived,
                lives = sabotageLives,
                maxLives = sabotageMaxLives,
                world = sabotageWorld,
                gameScoreGained = sabotageGameScoreDelta,
                finalResult = sabotageResult,
                hasHumanSaboteur = hasHumanSaboteur,
                saboteurAmmoRemaining = sabotageAmmoRemaining,
                onRetryRun = {
                    coroutineScope.launch {
                        retroViewInstance?.reset()
                        sabotageRunId++
                        runCatching { focusRequester.requestFocus() }
                    }
                },
                onExitToChallenges = {
                    onExitEmulator()
                }
            )
        }
    }
}

@Composable
private fun TouchButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = RetroWhite,
    onDown: () -> Unit,
    onUp: () -> Unit
) {
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            .border(1.5.dp, color.copy(alpha = 0.85f), CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onDown()
                        tryAwaitRelease()
                        onUp()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = PressStart2PFontFamily,
                fontSize = 12.sp,
                color = color
            )
        )
    }
}

@Composable
private fun PillButton(
    label: String,
    modifier: Modifier = Modifier,
    onDown: () -> Unit,
    onUp: () -> Unit
) {
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .border(1.5.dp, TextDim, RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onDown()
                        tryAwaitRelease()
                        onUp()
                    }
                )
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = PressStart2PFontFamily,
                fontSize = 8.sp,
                color = RetroWhite
            )
        )
    }
}

@Composable
private fun TopBarActionButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    isActive: Boolean,
    activeFillColor: Color,
    alwaysTinted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isActive || alwaysTinted) activeFillColor else BgDark
    val borderColor = if (isActive || alwaysTinted) accentColor else LineBorder
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accentColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            maxLines = 1,
            style = TextStyle(
                fontFamily = NunitoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                color = accentColor
            )
        )
    }
}

@Composable
private fun LivePlayerCameraBubble(
    playerNum: Int,
    bitmap: ImageBitmap?,
    bubbleSizeDp: Int = 108,
    labelOverride: String? = null,
    activePrank: CameraPrankEvent? = null
) {
    val ringColors = when (playerNum) {
        1 -> listOf(Color(0xFF22D3EE), Color(0xFF2563EB))
        2 -> listOf(Color(0xFFFB7185), Color(0xFFEF4444))
        3 -> listOf(Color(0xFF4ADE80), Color(0xFF16A34A))
        else -> listOf(Color(0xFFFACC15), Color(0xFFEA580C))
    }

    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(bubbleSizeDp.dp)
                    .shadow(10.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(ringColors))
                    .padding(3.5.dp)
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Cámara en directo P$playerNum",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(0xFF0B0F1A))
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(Color(0xFF1E293B), Color(0xFF090D16))
                                )
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = "Avatar P$playerNum",
                            tint = Color(0xCCFFFFFF),
                            modifier = Modifier.size((bubbleSizeDp * 0.52f).dp)
                        )
                    }
                }
            }

            if (activePrank != null) {
                CameraPrankAvatarEffect(
                    prank = activePrank,
                    bubbleSizeDp = bubbleSizeDp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xE60B101B))
                .border(1.5.dp, ringColors.first(), CircleShape)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
            )
            Text(
                text = labelOverride ?: "P$playerNum",
                style = TextStyle(
                    fontFamily = NunitoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    color = Color.White
                )
            )
        }
    }
}
