package com.example

import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dashboard.CustomPointerIcons
import com.example.dashboard.DashboardChallengesScreen
import com.example.dashboard.DashboardConsoleScreen
import com.example.dashboard.DashboardHomeScreen
import com.example.dashboard.DashboardIntroScreen
import com.example.dashboard.DashboardLaunchOverlay
import com.example.dashboard.DashboardPointerOverlay
import com.example.dashboard.DashboardRepository
import com.example.dashboard.LaunchRequest
import com.example.data.InputBridge
import com.example.data.InputModeController
import com.example.data.PadServer
import com.example.data.SupabaseGamesRepository
import com.example.ui.components.ConnectPadsDialog
import com.example.ui.screens.EmulatorScreen
import com.example.ui.theme.BgDark
import com.example.ui.theme.PixelBoxTheme
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.launch

enum class Screen {
    INTRO,
    HOME,
    CONSOLE,
    CHALLENGES,
    EMULATOR
}

class MainActivity : ComponentActivity() {

    companion object {
        var isPlayingGame: Boolean = false
        @Volatile
        var isUiOverlayOpen: Boolean = false
        var activeRetroView: GLRetroView? = null
        var padServerInstance: PadServer? = null
        var requestExitEmulator: (() -> Unit)? = null
    }

    private var lastHwStickDir: Int? = null
    private var lastHwStickMoveMs = 0L

    private fun hideWindowPointerImmediately() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                window.decorView.pointerIcon = CustomPointerIcons.getNullNativePointer(this)
            }
        }
    }

    private fun showWindowPointerImmediately() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && (!isPlayingGame || isUiOverlayOpen)) {
            runCatching {
                window.decorView.pointerIcon = CustomPointerIcons.getNativeHand(this)
            }
        }
    }

    @SuppressLint("RestrictedApi", "GestureBackNavigation")
    private fun dispatchSyntheticMenuKey(menuKey: Int) {
        InputModeController.onGamepadActivity()
        hideWindowPointerImmediately()

        if (menuKey == KeyEvent.KEYCODE_BACK) {
            onBackPressedDispatcher.onBackPressed()
            return
        }

        val inTouch = window.decorView.isInTouchMode
        val needsWake = inTouch || !InputModeController.hasLiveFocus()
        if (needsWake) {
            val restored = InputModeController.ensureScreenHasFocus()
            if (restored && menuKey == KeyEvent.KEYCODE_DPAD_CENTER) {
                // First press from pointer/touch mode brings focus cleanly onto the target instead of blind-clicking
                return
            }
        }

        val now = SystemClock.uptimeMillis()
        val downEv = KeyEvent(
            now,
            now,
            KeyEvent.ACTION_DOWN,
            menuKey,
            0,
            0,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            0,
            InputDevice.SOURCE_DPAD or InputDevice.SOURCE_GAMEPAD
        )
        val upEv = KeyEvent(
            now,
            now,
            KeyEvent.ACTION_UP,
            menuKey,
            0,
            0,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            0,
            InputDevice.SOURCE_DPAD or InputDevice.SOURCE_GAMEPAD
        )
        super.dispatchKeyEvent(downEv)
        super.dispatchKeyEvent(upEv)
    }

    private fun applyImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyImmersiveFullscreen()

        // Initialize User Profile Manager with last active PIN / profile
        runCatching { com.example.data.UserProfileManager.initialize(applicationContext) }
        runCatching { DashboardRepository.ensureLoaded(applicationContext) }
        showWindowPointerImmediately()

        // Initialize embedded PadServer (Ktor CIO on 0.0.0.0:8080) for mobile gamepads
        if (padServerInstance == null) {
            var dpadRepeatJob: kotlinx.coroutines.Job? = null
            var lastStickDir: Int? = null
            var lastStickMoveMs = 0L
            val navigationScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)

            padServerInstance = PadServer(
                appContext = applicationContext,
                defaultPort = 8080,
                onButton = { player, button, down ->
                    val retro = activeRetroView
                    if (retro != null && !isUiOverlayOpen) {
                        val match = com.example.multiplayer.OnlineTurnMatchManager.state.value
                        val activeSys = padServerInstance?.currentSystem?.value ?: "nes"
                        if (match.isInMatch) {
                            if (match.isMyTurn || !down) {
                                InputBridge.sendPad(retro, match.mySlot, button, down, activeSys)
                            }
                        } else {
                            InputBridge.sendPad(retro, player, button, down, activeSys)
                        }
                    } else {
                        val menuKey = InputBridge.getMenuKeyCode(button)
                        runOnUiThread {
                            InputModeController.onGamepadActivity()
                            hideWindowPointerImmediately()
                            if (menuKey != null) {
                                if (down) {
                                    dispatchSyntheticMenuKey(menuKey)

                                    // Smooth D-pad repeat while held
                                    if (button.uppercase() in listOf("UP", "DOWN", "LEFT", "RIGHT")) {
                                        dpadRepeatJob?.cancel()
                                        dpadRepeatJob = navigationScope.launch {
                                            kotlinx.coroutines.delay(280)
                                            while (dpadRepeatJob?.isActive == true) {
                                                dispatchSyntheticMenuKey(menuKey)
                                                kotlinx.coroutines.delay(115)
                                            }
                                        }
                                    }
                                } else {
                                    dpadRepeatJob?.cancel()
                                }
                            } else if (down && !InputModeController.hasLiveFocus()) {
                                InputModeController.ensureScreenHasFocus()
                            }
                        }
                    }
                },
                onAxis = { player, stick, x, y ->
                    val retro = activeRetroView
                    if (retro != null && !isUiOverlayOpen) {
                        val match = com.example.multiplayer.OnlineTurnMatchManager.state.value
                        if (match.isInMatch) {
                            val moving = kotlin.math.abs(x) > 0.05f || kotlin.math.abs(y) > 0.05f
                            if (match.isMyTurn || !moving) {
                                InputBridge.sendAxis(retro, match.mySlot, stick, x, y)
                            }
                        } else {
                            InputBridge.sendAxis(retro, player, stick, x, y)
                        }
                    } else if (stick.equals("L", ignoreCase = true)) {
                        val dirKey = when {
                            x < -0.58f && kotlin.math.abs(x) >= kotlin.math.abs(y) -> KeyEvent.KEYCODE_DPAD_LEFT
                            x > 0.58f && kotlin.math.abs(x) >= kotlin.math.abs(y) -> KeyEvent.KEYCODE_DPAD_RIGHT
                            y < -0.58f -> KeyEvent.KEYCODE_DPAD_UP
                            y > 0.58f -> KeyEvent.KEYCODE_DPAD_DOWN
                            else -> null
                        }
                        if (dirKey == null) {
                            lastStickDir = null
                        } else {
                            val now = SystemClock.uptimeMillis()
                            if (dirKey != lastStickDir || now - lastStickMoveMs >= 200L) {
                                lastStickDir = dirKey
                                lastStickMoveMs = now
                                runOnUiThread {
                                    dispatchSyntheticMenuKey(dirKey)
                                }
                            }
                        }
                    }
                },
                onMenu = { _ ->
                    runOnUiThread {
                        InputModeController.onGamepadActivity()
                        hideWindowPointerImmediately()
                        if (isPlayingGame && !isUiOverlayOpen) {
                            requestExitEmulator?.invoke()
                        } else {
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            ).also { server ->
                server.setCameraPreference(DashboardRepository.loadTheme(applicationContext).cameraEnabled)
                server.onLocalCameraFrameBase64 = { playerNum, b64 ->
                    if (playerNum == 1) {
                        com.example.multiplayer.OnlineTurnMatchManager.pushLocalCameraFrame(b64)
                    }
                }
                server.onCameraPrank = { playerNum, prankId ->
                    val match = com.example.multiplayer.OnlineTurnMatchManager.state.value
                    if (match.isInMatch) {
                        com.example.multiplayer.OnlineTurnMatchManager.sendCameraPrank(prankId)
                    } else {
                        val otherCam = server.cameraFrames.value.keys.firstOrNull { it != playerNum }
                        server.triggerLocalCameraPrank(otherCam ?: playerNum, prankId)
                    }
                }
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    server.start()
                }
            }
        }

        setContent {
            PixelBoxTheme {
                PixelBoxApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveFullscreen()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveFullscreen()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        padServerInstance?.stop()
        padServerInstance = null
        activeRetroView = null
        requestExitEmulator = null
        InputModeController.currentFocusRestorer = null
    }

    private fun isGamepadOrDpadKey(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_MODE -> true
            else -> false
        }
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (!isPlayingGame || isUiOverlayOpen) {
            val isJoystick = ev.isFromSource(InputDevice.SOURCE_JOYSTICK) ||
                ev.isFromSource(InputDevice.SOURCE_GAMEPAD)
            if (isJoystick) {
                val ax = ev.getAxisValue(MotionEvent.AXIS_X)
                val ay = ev.getAxisValue(MotionEvent.AXIS_Y)
                val hx = ev.getAxisValue(MotionEvent.AXIS_HAT_X)
                val hy = ev.getAxisValue(MotionEvent.AXIS_HAT_Y)
                val useX = if (kotlin.math.abs(hx) >= kotlin.math.abs(ax)) hx else ax
                val useY = if (kotlin.math.abs(hy) >= kotlin.math.abs(ay)) hy else ay
                val dirKey = when {
                    useX < -0.58f && kotlin.math.abs(useX) >= kotlin.math.abs(useY) -> KeyEvent.KEYCODE_DPAD_LEFT
                    useX > 0.58f && kotlin.math.abs(useX) >= kotlin.math.abs(useY) -> KeyEvent.KEYCODE_DPAD_RIGHT
                    useY < -0.58f -> KeyEvent.KEYCODE_DPAD_UP
                    useY > 0.58f -> KeyEvent.KEYCODE_DPAD_DOWN
                    else -> null
                }
                if (dirKey == null) {
                    lastHwStickDir = null
                } else {
                    val now = SystemClock.uptimeMillis()
                    if (dirKey != lastHwStickDir || now - lastHwStickMoveMs >= 200L) {
                        lastHwStickDir = dirKey
                        lastHwStickMoveMs = now
                        dispatchSyntheticMenuKey(dirKey)
                    }
                    return true
                }
            } else {
                val isPointerSource = ev.isFromSource(InputDevice.SOURCE_MOUSE) ||
                    ev.isFromSource(InputDevice.SOURCE_TOUCHPAD) ||
                    ev.isFromSource(InputDevice.SOURCE_CLASS_POINTER)
                if (isPointerSource) {
                    val wasGamepad = InputModeController.isGamepadMode.value
                    val isExplicit = ev.actionMasked == MotionEvent.ACTION_HOVER_ENTER ||
                        ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS ||
                        ev.actionMasked == MotionEvent.ACTION_SCROLL
                    InputModeController.onPointerMotion(ev.x, ev.y, forceShow = isExplicit)
                    if (wasGamepad && !InputModeController.isGamepadMode.value) {
                        showWindowPointerImmediately()
                    }
                }
            }
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    /**
     * Map controller buttons A and B to DPAD_CENTER and BACK for retro navigation,
     * and switch cleanly out of pointer mode whenever gamepad or D-pad keys are pressed.
     */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isPlayingGame && !isUiOverlayOpen) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN) {
                requestExitEmulator?.invoke()
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        val isControllerKey = isGamepadOrDpadKey(event.keyCode) ||
            event.isFromSource(InputDevice.SOURCE_GAMEPAD) ||
            event.isFromSource(InputDevice.SOURCE_JOYSTICK)
        if (isControllerKey) {
            InputModeController.onGamepadActivity()
            hideWindowPointerImmediately()
        }

        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_ESCAPE -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    onBackPressedDispatcher.onBackPressed()
                }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_A -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    dispatchSyntheticMenuKey(KeyEvent.KEYCODE_DPAD_CENTER)
                }
                return true
            }
        }

        if (event.action == KeyEvent.ACTION_DOWN &&
            isGamepadOrDpadKey(event.keyCode) &&
            (window.decorView.isInTouchMode || !InputModeController.hasLiveFocus())
        ) {
            val restored = InputModeController.ensureScreenHasFocus()
            if (restored && event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
                return true
            }
        }

        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun PixelBoxApp() {
    val appContext = LocalContext.current

    var currentScreen by remember { mutableStateOf(Screen.INTRO) }
    var returnScreenAfterEmulator by remember { mutableStateOf(Screen.HOME) }
    var activeConsoleKey by remember { mutableStateOf("nes") }
    var themeConfig by remember { mutableStateOf(DashboardRepository.loadTheme(appContext)) }
    var pendingLaunchRequest by remember { mutableStateOf<LaunchRequest?>(null) }
    var activeGameForEmulator by remember { mutableStateOf<com.example.model.GameInfo?>(null) }
    var showConnectPadsDialog by remember { mutableStateOf(false) }
    var showOnlineTurnDialog by remember { mutableStateOf(false) }
    var isSpeedrunMode by remember { mutableStateOf(false) }
    var isSabotageMode by remember { mutableStateOf(false) }
    var isSabotageResultVisible by remember { mutableStateOf(false) }
    var focusRestoreTick by remember { mutableIntStateOf(0) }
    var hadExternalOverlay by remember { mutableStateOf(false) }

    val onlineMatchState by com.example.multiplayer.OnlineTurnMatchManager.state.collectAsStateWithLifecycle()
    val supabaseGames by SupabaseGamesRepository.gamesList.collectAsStateWithLifecycle()
    val isSupabaseLoading by SupabaseGamesRepository.isLoading.collectAsStateWithLifecycle()

    fun launchSmb3OnlineMatch() {
        val smb3 = com.example.ui.components.findSmb3Game(supabaseGames)
        val nesConsole = DashboardRepository.getConsoleByKey(appContext, "nes")
        showOnlineTurnDialog = false
        showConnectPadsDialog = false
        pendingLaunchRequest = LaunchRequest(
            title = smb3?.title ?: "Super Mario Bros. 3",
            emulatorName = "Nintendo NES · Modo 2 Casas",
            consoleKey = "nes",
            iconAsset = DashboardRepository.getImgAsset(appContext, "nes"),
            c1 = nesConsole?.s1 ?: themeConfig.palette.a1,
            c2 = nesConsole?.s2 ?: themeConfig.palette.a2,
            coverSource = smb3?.coverUrl ?: nesConsole?.topGames?.firstOrNull()?.coverAsset,
            sourceRectPx = null,
            supabaseGame = smb3,
            isSpeedrun = false,
            isSabotageMode = false
        )
    }

    val hasExternalOverlay = pendingLaunchRequest != null || showConnectPadsDialog || showOnlineTurnDialog || isSabotageResultVisible
    MainActivity.isUiOverlayOpen = hasExternalOverlay
    LaunchedEffect(hasExternalOverlay) {
        if (hadExternalOverlay && !hasExternalOverlay) {
            focusRestoreTick++
        }
        hadExternalOverlay = hasExternalOverlay
    }

    MainActivity.requestExitEmulator = {
        MainActivity.isPlayingGame = false
        isSpeedrunMode = false
        isSabotageMode = false
        isSabotageResultVisible = false
        currentScreen = returnScreenAfterEmulator
    }

    LaunchedEffect(Unit) {
        SupabaseGamesRepository.loadGamesFromSupabase()
    }

    LaunchedEffect(onlineMatchState.pendingLaunchSmb3, supabaseGames, isSupabaseLoading) {
        if (onlineMatchState.pendingLaunchSmb3 && !isSupabaseLoading && currentScreen != Screen.EMULATOR && pendingLaunchRequest == null) {
            com.example.multiplayer.OnlineTurnMatchManager.consumePendingLaunchSmb3()
            launchSmb3OnlineMatch()
        }
    }

    LaunchedEffect(themeConfig.cameraEnabled, currentScreen) {
        val pad = MainActivity.padServerInstance ?: return@LaunchedEffect
        pad.setCameraPreference(themeConfig.cameraEnabled)
        pad.setInGameplay(currentScreen == Screen.EMULATOR)
    }

    DashboardPointerOverlay(enabled = currentScreen != Screen.EMULATOR || hasExternalOverlay) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
        ) {
            when (currentScreen) {
                Screen.INTRO -> {
                    MainActivity.isPlayingGame = false
                    DashboardIntroScreen(
                        onIntroComplete = { universe ->
                            val updated = themeConfig.copy(universeName = universe.name)
                            themeConfig = updated
                            DashboardRepository.saveTheme(appContext, updated)
                            currentScreen = Screen.HOME
                        }
                    )
                }
                Screen.HOME -> {
                    MainActivity.isPlayingGame = false
                    DashboardHomeScreen(
                        themeConfig = themeConfig,
                        isExternalOverlayOpen = hasExternalOverlay,
                        externalFocusRestoreTick = focusRestoreTick,
                        onUpdateTheme = { updated ->
                            themeConfig = updated
                            DashboardRepository.saveTheme(appContext, updated)
                        },
                        onOpenConsole = { consoleKey ->
                            activeConsoleKey = consoleKey
                            currentScreen = Screen.CONSOLE
                        },
                        onOpenConnectPads = { showConnectPadsDialog = true },
                        onOpenOnlineMatch = { showOnlineTurnDialog = true },
                        onOpenChallenges = { currentScreen = Screen.CHALLENGES },
                        onLaunchGame = { req ->
                            pendingLaunchRequest = req
                        },
                        onBackToIntro = {
                            currentScreen = Screen.INTRO
                        }
                    )
                }
                Screen.CONSOLE -> {
                    MainActivity.isPlayingGame = false
                    DashboardConsoleScreen(
                        initialConsoleKey = activeConsoleKey,
                        themeConfig = themeConfig,
                        isExternalOverlayOpen = hasExternalOverlay,
                        externalFocusRestoreTick = focusRestoreTick,
                        onClose = { currentScreen = Screen.HOME },
                        onLaunchGame = { req ->
                            pendingLaunchRequest = req
                        }
                    )
                }
                Screen.CHALLENGES -> {
                    MainActivity.isPlayingGame = false
                    DashboardChallengesScreen(
                        themeConfig = themeConfig,
                        isExternalOverlayOpen = hasExternalOverlay,
                        externalFocusRestoreTick = focusRestoreTick,
                        onClose = { currentScreen = Screen.HOME },
                        onLaunchSmb3Sabotage = { smb3Game ->
                            val nesConsole = DashboardRepository.getConsoleByKey(appContext, "nes")
                            pendingLaunchRequest = LaunchRequest(
                                title = smb3Game?.title ?: "Super Mario Bros. 3",
                                emulatorName = "Nintendo NES · Modo Sabotajes",
                                consoleKey = "nes",
                                iconAsset = DashboardRepository.getImgAsset(appContext, "nes"),
                                c1 = nesConsole?.s1 ?: themeConfig.palette.a1,
                                c2 = nesConsole?.s2 ?: themeConfig.palette.a2,
                                coverSource = smb3Game?.coverUrl ?: nesConsole?.topGames?.firstOrNull()?.coverAsset,
                                sourceRectPx = null,
                                supabaseGame = smb3Game,
                                isSpeedrun = false,
                                isSabotageMode = true
                            )
                        }
                    )
                }
                Screen.EMULATOR -> {
                    MainActivity.isPlayingGame = true
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BgDark)
                            .windowInsetsPadding(WindowInsets.displayCutout)
                    ) {
                        activeGameForEmulator?.let { gameInfo ->
                            EmulatorScreen(
                                gameTitle = gameInfo.title,
                                initialGameInfo = gameInfo,
                                isSpeedrunMode = isSpeedrunMode,
                                isSabotageMode = isSabotageMode,
                                cameraEnabled = themeConfig.cameraEnabled,
                                onSetCameraEnabled = { enabled ->
                                    val updated = themeConfig.copy(cameraEnabled = enabled)
                                    themeConfig = updated
                                    DashboardRepository.saveTheme(appContext, updated)
                                    MainActivity.padServerInstance?.setCameraPreference(enabled)
                                },
                                onSabotageResultVisibleChanged = { isSabotageResultVisible = it },
                                onOpenConnectPads = { showConnectPadsDialog = true },
                                onExitEmulator = {
                                    MainActivity.isPlayingGame = false
                                    isSpeedrunMode = false
                                    isSabotageMode = false
                                    isSabotageResultVisible = false
                                    currentScreen = returnScreenAfterEmulator
                                }
                            )
                        } ?: run {
                            MainActivity.isPlayingGame = false
                            isSpeedrunMode = false
                            isSabotageMode = false
                            isSabotageResultVisible = false
                            currentScreen = returnScreenAfterEmulator
                        }
                    }
                }
            }

            // Launch animation overlay -> directly transitions into EmulatorScreen once ROM is ready
            pendingLaunchRequest?.let { req ->
                DashboardLaunchOverlay(
                    request = req,
                    onLaunchReady = { gameInfo, speedrun ->
                        pendingLaunchRequest = null
                        isSpeedrunMode = speedrun
                        isSabotageMode = req.isSabotageMode
                        activeGameForEmulator = gameInfo
                        val resolvedSys = InputBridge.resolveSystemId(gameInfo.system)
                        MainActivity.padServerInstance?.setSystem(resolvedSys)
                        returnScreenAfterEmulator = when (currentScreen) {
                            Screen.CONSOLE -> Screen.CONSOLE
                            Screen.CHALLENGES -> Screen.CHALLENGES
                            else -> Screen.HOME
                        }
                        currentScreen = Screen.EMULATOR
                    },
                    onCancel = {
                        pendingLaunchRequest = null
                    }
                )
            }

            // Modal Connect Pads QR Dialog (accessible from Home topbar pill or Emulator pause menu)
            if (showConnectPadsDialog) {
                val padServer = MainActivity.padServerInstance
                val connectedPlayers by padServer?.connectedPlayers?.collectAsStateWithLifecycle(emptySet())
                    ?: remember { mutableStateOf(emptySet()) }
                val activePadSystem by padServer?.currentSystem?.collectAsStateWithLifecycle("nes")
                    ?: remember { mutableStateOf("nes") }
                ConnectPadsDialog(
                    serverPort = padServer?.activePort?.value ?: 8080,
                    currentSystem = activePadSystem,
                    connectedPlayers = connectedPlayers,
                    palette = themeConfig.palette,
                    onOpenOnlineMatch = { showOnlineTurnDialog = true },
                    onDismiss = { showConnectPadsDialog = false }
                )
            }

            if (showOnlineTurnDialog) {
                com.example.ui.components.OnlineTurnMatchDialog(
                    palette = themeConfig.palette,
                    cameraEnabled = themeConfig.cameraEnabled,
                    onToggleCamera = { enabled ->
                        val updated = themeConfig.copy(cameraEnabled = enabled)
                        themeConfig = updated
                        DashboardRepository.saveTheme(appContext, updated)
                        MainActivity.padServerInstance?.setCameraPreference(enabled)
                    },
                    onLaunchSmb3 = { launchSmb3OnlineMatch() },
                    onDismiss = { showOnlineTurnDialog = false }
                )
            }
        }
    }
}
