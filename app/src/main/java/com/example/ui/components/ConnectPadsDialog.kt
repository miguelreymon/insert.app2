package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.dashboard.DashboardAccentPalette
import com.example.dashboard.DashboardImage
import com.example.dashboard.DashboardRepository
import com.example.dashboard.LocalDashboardFocusEnabled
import com.example.dashboard.StageScale
import com.example.dashboard.dashboardFocusable
import com.example.data.InputBridge
import com.example.data.InputModeController
import com.example.data.NetworkIpInfo
import com.example.data.NetworkUtils
import com.example.data.PadServer
import com.example.data.QrCodeHelper
import com.example.ui.theme.DosisFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min

private enum class PadConnectionMode {
    ONLINE_HTTPS,
    LOCAL_WIFI
}

@Composable
fun ConnectPadsDialog(
    serverPort: Int = 8080,
    currentSystem: String = "nes",
    connectedPlayers: Set<Int> = emptySet(),
    palette: DashboardAccentPalette? = null,
    onOpenOnlineMatch: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val themeConfig = remember(context) { DashboardRepository.loadTheme(context) }
    val activePalette = remember(palette, themeConfig) { palette ?: themeConfig.palette }
    val cameraEnabled = themeConfig.cameraEnabled

    val padServer = MainActivity.padServerInstance
    val isRunning by padServer?.isServerRunning?.collectAsStateWithLifecycle(true)
        ?: remember { mutableStateOf(true) }
    val activePort by padServer?.activePort?.collectAsStateWithLifecycle(serverPort)
        ?: remember { mutableStateOf(serverPort) }
    val observedSystem by padServer?.currentSystem?.collectAsStateWithLifecycle(currentSystem)
        ?: remember { mutableStateOf(currentSystem) }
    val liveConnectedPlayers by padServer?.connectedPlayers?.collectAsStateWithLifecycle(connectedPlayers)
        ?: remember { mutableStateOf(connectedPlayers) }
    val roomCode by padServer?.roomCode?.collectAsStateWithLifecycle("------")
        ?: remember { mutableStateOf("------") }
    val isRealtimeConnected by padServer?.isRealtimeConnected?.collectAsStateWithLifecycle(false)
        ?: remember { mutableStateOf(false) }
    val cameraFrames by padServer?.cameraFrames?.collectAsStateWithLifecycle(emptyMap())
        ?: remember { mutableStateOf(emptyMap()) }

    val activeSystem = InputBridge.resolveSystemId(observedSystem)
    val baseHttpsUrl = remember(context) { DashboardRepository.loadHttpsPadUrl(context) }

    var connectionMode by remember { mutableStateOf(PadConnectionMode.ONLINE_HTTPS) }
    var detectedIps by remember { mutableStateOf<List<NetworkIpInfo>>(emptyList()) }
    var selectedIp by remember { mutableStateOf<String?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val closeFocusRequester = remember { FocusRequester() }
    val onlineMatchFocusRequester = remember { FocusRequester() }
    val onlineModeFocusRequester = remember { FocusRequester() }
    val wifiModeFocusRequester = remember { FocusRequester() }
    val newCodeFocusRequester = remember { FocusRequester() }
    val onlineMatchState by com.example.multiplayer.OnlineTurnMatchManager.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (padServer != null && !isRunning) {
            withContext(Dispatchers.IO) { padServer.start() }
        }
        val allIps = withContext(Dispatchers.IO) { NetworkUtils.getAllIpAddresses(context) }
        val primaryIp = withContext(Dispatchers.IO) { NetworkUtils.getLocalIpAddress(context) }
        detectedIps = allIps.filterNot { it.ip.startsWith("10.0.2.") }.ifEmpty { allIps }
        selectedIp = primaryIp ?: detectedIps.firstOrNull()?.ip ?: "192.168.1.100"
        delay(80)
        runCatching { closeFocusRequester.requestFocus() }
    }

    val targetIp = selectedIp?.takeIf { it.isNotBlank() } ?: "192.168.1.100"
    val localPadUrl = "http://$targetIp:$activePort/pad?sys=$activeSystem"
    val onlinePadUrl = remember(baseHttpsUrl, roomCode, activeSystem, padServer) {
        padServer?.getOnlinePadUrl(baseHttpsUrl)
            ?: "${PadServer.DEFAULT_ONLINE_PAD_URL}?room=$roomCode&sys=$activeSystem"
    }

    val activeQrUrl = when (connectionMode) {
        PadConnectionMode.LOCAL_WIFI -> localPadUrl
        PadConnectionMode.ONLINE_HTTPS -> onlinePadUrl
    }

    LaunchedEffect(activeQrUrl) {
        qrBitmap = withContext(Dispatchers.Default) {
            QrCodeHelper.generateQrBitmap(
                content = activeQrUrl,
                sizePx = 512,
                darkColor = android.graphics.Color.BLACK,
                lightColor = android.graphics.Color.WHITE
            )
        }
    }

    BackHandler {
        onDismiss()
    }

    DisposableEffect(Unit) {
        val restorer = { runCatching { closeFocusRequester.requestFocus() }.isSuccess }
        InputModeController.currentFocusRestorer = restorer
        onDispose {
            if (InputModeController.currentFocusRestorer === restorer) {
                InputModeController.currentFocusRestorer = null
            }
        }
    }

    CompositionLocalProvider(LocalDashboardFocusEnabled provides true) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(250f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val u = min(maxWidth.value / 1920f, maxHeight.value / 1080f).coerceAtLeast(0.32f)
            val s = remember(u) { StageScale(u) }
            val shownIps = detectedIps.take(3)
            val ipFocusReqs = remember(shownIps.size) { List(shownIps.size) { FocusRequester() } }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(s.dp(15f)),
                modifier = Modifier
                    .width(s.dp(700f))
                    .heightIn(max = maxHeight * 0.92f)
                    .shadow(s.dp(28f), RoundedCornerShape(s.dp(40f)))
                    .clip(RoundedCornerShape(s.dp(40f)))
                    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD8E4F7))))
                    .clickable(enabled = false) {}
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = s.dp(42f), vertical = s.dp(32f))
                    .testTag("connect_pads_dialog")
            ) {
                DashboardImage(
                    source = "res:mandos",
                    contentDescription = "Mandos",
                    modifier = Modifier.size(s.dp(58f)),
                    contentScale = ContentScale.Fit
                )

                Text(
                    text = "CONECTAR MANDOS",
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(34f),
                        color = Color(0xFF1D2A44)
                    )
                )

                // Mode Switcher Pills: Online (Default, automatic + camera) vs Wi-Fi Local (Offline LAN)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val onlineSelected = connectionMode == PadConnectionMode.ONLINE_HTTPS
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(
                                if (onlineSelected) Color(0xFF1D2A44) else Color.White.copy(alpha = 0.85f)
                            )
                            .border(
                                s.dp(1.5f),
                                if (onlineSelected) Color(0xFF1D2A44) else Color(0xFFCFDCF2),
                                CircleShape
                            )
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = newCodeFocusRequester
                                left = FocusRequester.Cancel
                                right = wifiModeFocusRequester
                            }
                            .dashboardFocusable(
                                accentColor = activePalette.a1,
                                cornerRadius = s.dp(28f),
                                focusScale = 1.04f,
                                focusRequester = onlineModeFocusRequester,
                                onClick = { connectionMode = PadConnectionMode.ONLINE_HTTPS }
                            )
                            .padding(horizontal = s.dp(18f), vertical = s.dp(10f))
                            .testTag("mode_online_https")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = "Modo Online con cámara",
                            tint = if (onlineSelected) Color.White else Color(0xFF1D2A44),
                            modifier = Modifier.size(s.dp(20f))
                        )
                        Text(
                            text = if (cameraEnabled) "Online · Cámara activa" else "Mando Online",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = s.sp(18f),
                                color = if (onlineSelected) Color.White else Color(0xFF1D2A44)
                            )
                        )
                    }

                    val wifiSelected = connectionMode == PadConnectionMode.LOCAL_WIFI
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(
                                if (wifiSelected) Color(0xFF1D2A44) else Color.White.copy(alpha = 0.85f)
                            )
                            .border(
                                s.dp(1.5f),
                                if (wifiSelected) Color(0xFF1D2A44) else Color(0xFFCFDCF2),
                                CircleShape
                            )
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = if (shownIps.size > 1) ipFocusReqs[0] else closeFocusRequester
                                left = onlineModeFocusRequester
                                right = FocusRequester.Cancel
                            }
                            .dashboardFocusable(
                                accentColor = activePalette.a1,
                                cornerRadius = s.dp(28f),
                                focusScale = 1.04f,
                                focusRequester = wifiModeFocusRequester,
                                onClick = { connectionMode = PadConnectionMode.LOCAL_WIFI }
                            )
                            .padding(horizontal = s.dp(18f), vertical = s.dp(10f))
                            .testTag("mode_wifi_local")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = "Modo Wi-Fi Local",
                            tint = if (wifiSelected) Color.White else Color(0xFF1D2A44),
                            modifier = Modifier.size(s.dp(20f))
                        )
                        Text(
                            text = "Wi-Fi Local",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = s.sp(18f),
                                color = if (wifiSelected) Color.White else Color(0xFF1D2A44)
                            )
                        )
                    }
                }

                if (connectionMode == PadConnectionMode.ONLINE_HTTPS) {
                    Text(
                        text = if (cameraEnabled) {
                            "Escanea el QR con tu móvil para conectarlo automáticamente y usar la cámara frontal en directo"
                        } else {
                            "Escanea este código QR con la cámara de tu móvil para conectar el mando al instante"
                        },
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = s.sp(20f),
                            color = Color(0xFF4B5A78)
                        )
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.92f))
                                .border(s.dp(1.5f), Color(0xFFCFDCF2), CircleShape)
                                .padding(horizontal = s.dp(16f), vertical = s.dp(8f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(s.dp(11f))
                                    .clip(CircleShape)
                                    .background(
                                        if (isRealtimeConnected) Color(0xFF2FBF50) else Color(0xFFF59E0B)
                                    )
                            )
                            Text(
                                text = "SALA: $roomCode",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(20f),
                                    color = Color(0xFF1D2A44)
                                )
                            )
                            Text(
                                text = if (isRealtimeConnected) "· En línea" else "· Conectando",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = s.sp(16f),
                                    color = if (isRealtimeConnected) Color(0xFF1A6B2E) else Color(0xFFB45309)
                                )
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.85f))
                                .border(s.dp(1.5f), Color(0xFFCFDCF2), CircleShape)
                                .focusProperties {
                                    up = onlineModeFocusRequester
                                    down = if (onOpenOnlineMatch != null) onlineMatchFocusRequester else closeFocusRequester
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                }
                                .dashboardFocusable(
                                    accentColor = activePalette.a1,
                                    cornerRadius = s.dp(24f),
                                    focusScale = 1.04f,
                                    focusRequester = newCodeFocusRequester,
                                    onClick = { padServer?.regenerateRoomCode() }
                                )
                                .padding(horizontal = s.dp(14f), vertical = s.dp(8f))
                                .testTag("btn_new_room_code")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Cambiar código de sala",
                                tint = Color(0xFF1D2A44),
                                modifier = Modifier.size(s.dp(18f))
                            )
                            Text(
                                text = "Nuevo código",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = s.sp(16f),
                                    color = Color(0xFF1D2A44)
                                )
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (cameraEnabled) {
                            "Escanea este QR en el mismo Wi-Fi (para usar cámara web en el móvil selecciona Mando Online)"
                        } else {
                            "Escanea este código QR con la cámara de tu móvil en el mismo Wi-Fi"
                        },
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = s.sp(20f),
                            color = Color(0xFF4B5A78)
                        )
                    )
                }

                // Clean white QR container
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(s.dp(256f))
                        .shadow(s.dp(12f), RoundedCornerShape(s.dp(24f)))
                        .clip(RoundedCornerShape(s.dp(24f)))
                        .background(Color.White)
                        .border(s.dp(2f), Color(0xFFCFDCF2), RoundedCornerShape(s.dp(24f)))
                        .padding(s.dp(14f))
                ) {
                    val bmp = qrBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Código QR para conectar mando",
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = "Generando QR…",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = s.sp(20f),
                                color = Color(0xFF4B5A78)
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.88f))
                        .border(s.dp(1.5f), Color(0xFFCFDCF2), CircleShape)
                        .padding(horizontal = s.dp(18f), vertical = s.dp(7f))
                ) {
                    Text(
                        text = activeQrUrl,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = s.sp(17f),
                            color = Color(0xFF1D2A44)
                        )
                    )
                }

                if (connectionMode == PadConnectionMode.LOCAL_WIFI && shownIps.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        shownIps.forEachIndexed { idx, ipInfo ->
                            val selected = ipInfo.ip == selectedIp
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color(0xFF1D2A44) else Color.White.copy(alpha = 0.75f)
                                    )
                                    .focusProperties {
                                        up = wifiModeFocusRequester
                                        down = closeFocusRequester
                                        left = if (idx > 0) ipFocusReqs[idx - 1] else FocusRequester.Cancel
                                        right = if (idx < shownIps.lastIndex) ipFocusReqs[idx + 1] else FocusRequester.Cancel
                                    }
                                    .dashboardFocusable(
                                        accentColor = activePalette.a1,
                                        cornerRadius = s.dp(20f),
                                        focusScale = 1.04f,
                                        focusRequester = ipFocusReqs[idx],
                                        onClick = { selectedIp = ipInfo.ip }
                                    )
                                    .padding(horizontal = s.dp(14f), vertical = s.dp(10f))
                            ) {
                                Text(
                                    text = "${ipInfo.type} · ${ipInfo.ip}",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = s.sp(16f),
                                        color = if (selected) Color.White else Color(0xFF4B5A78)
                                    )
                                )
                            }
                        }
                    }
                }

                // Live 4-player connection pills with active camera badge
                Row(
                    horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (p in 1..4) {
                        val active = liveConnectedPlayers.contains(p)
                        val hasCam = cameraFrames.containsKey(p)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (active) Color(0xFFE7F6EA) else Color.White.copy(alpha = 0.65f)
                                )
                                .border(
                                    s.dp(1.5f),
                                    if (active) Color(0xFF2FBF50) else Color(0xFFCFDCF2),
                                    CircleShape
                                )
                                .padding(horizontal = s.dp(14f), vertical = s.dp(6f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(s.dp(10f))
                                    .clip(CircleShape)
                                    .background(if (active) Color(0xFF2FBF50) else Color(0xFFA0AEC0))
                            )
                            Text(
                                text = "P$p",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(18f),
                                    color = if (active) Color(0xFF1A6B2E) else Color(0xFF4B5A78)
                                )
                            )
                            if (hasCam) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = "Cámara P$p activa",
                                    tint = Color(0xFF1A6B2E),
                                    modifier = Modifier.size(s.dp(17f))
                                )
                            }
                        }
                    }
                }

                if (onOpenOnlineMatch != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(
                                if (onlineMatchState.isInMatch) {
                                    Brush.linearGradient(listOf(Color(0xFF16A34A), Color(0xFF15803D)))
                                } else {
                                    Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFFB91C1C)))
                                }
                            )
                            .focusProperties {
                                up = when {
                                    connectionMode == PadConnectionMode.LOCAL_WIFI && shownIps.size > 1 -> ipFocusReqs[0]
                                    connectionMode == PadConnectionMode.LOCAL_WIFI -> wifiModeFocusRequester
                                    else -> newCodeFocusRequester
                                }
                                down = closeFocusRequester
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            }
                            .dashboardFocusable(
                                accentColor = activePalette.a1,
                                cornerRadius = s.dp(28f),
                                focusRequester = onlineMatchFocusRequester,
                                onClick = {
                                    onDismiss()
                                    onOpenOnlineMatch()
                                }
                            )
                            .padding(horizontal = s.dp(24f), vertical = s.dp(10f))
                            .testTag("btn_open_online_match_from_pads")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(s.dp(10f))
                                .clip(CircleShape)
                                .background(if (onlineMatchState.isInMatch) Color(0xFF86EFAC) else Color(0xFFFACC15))
                        )
                        Text(
                            text = if (onlineMatchState.isInMatch) {
                                "Modo 2 Casas · SALA ${onlineMatchState.matchCode}"
                            } else {
                                "Modo 2 Casas · Mario 3"
                            },
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = s.sp(18f),
                                color = Color.White
                            )
                        )
                    }
                }

                // Glossy Close pill
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(s.dp(62f))
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(activePalette.a1, activePalette.a2)))
                        .focusProperties {
                            up = when {
                                onOpenOnlineMatch != null -> onlineMatchFocusRequester
                                connectionMode == PadConnectionMode.LOCAL_WIFI && shownIps.size > 1 -> ipFocusReqs[0]
                                connectionMode == PadConnectionMode.LOCAL_WIFI -> wifiModeFocusRequester
                                else -> newCodeFocusRequester
                            }
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        }
                        .dashboardFocusable(
                            accentColor = activePalette.a1,
                            cornerRadius = s.dp(32f),
                            focusRequester = closeFocusRequester,
                            onClick = onDismiss
                        )
                        .padding(horizontal = s.dp(38f))
                        .testTag("btn_close_connect_pads")
                ) {
                    Text(
                        text = "Cerrar",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(24f),
                            color = Color.White
                        )
                    )
                }
            }
        }
    }
}
