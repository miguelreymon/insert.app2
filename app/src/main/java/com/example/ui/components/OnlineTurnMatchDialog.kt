package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dashboard.DashboardAccentPalette
import com.example.dashboard.DashboardImage
import com.example.dashboard.LocalDashboardFocusEnabled
import com.example.dashboard.StageScale
import com.example.dashboard.dashboardFocusable
import com.example.dashboard.findSupabaseGameMatch
import com.example.dashboard.gamesForDashboardConsole
import com.example.data.InputModeController
import com.example.data.SupabaseGamesRepository
import com.example.model.GameInfo
import com.example.multiplayer.MatchRole
import com.example.multiplayer.OnlineTurnMatchManager
import com.example.ui.theme.DosisFontFamily
import kotlinx.coroutines.delay
import kotlin.math.min

fun findSmb3Game(catalog: List<GameInfo>): GameInfo? {
    val nesGames = gamesForDashboardConsole("nes", catalog).ifEmpty { catalog }
    val normalizedMatches = nesGames.filter { game ->
        val t = game.title.lowercase()
        t.contains("mario") && (t.contains("3") || t.contains("iii"))
    }
    normalizedMatches.firstOrNull {
        it.title.lowercase().replace(".", "").contains("super mario bros 3")
    }?.let { return it }
    normalizedMatches.firstOrNull()?.let { return it }

    catalog.firstOrNull { game ->
        val t = game.title.lowercase().replace(".", "")
        t.contains("super mario bros 3")
    }?.let { return it }

    return findSupabaseGameMatch("Super Mario Bros 3", "nes", catalog)
}

@Composable
fun OnlineTurnMatchDialog(
    palette: DashboardAccentPalette,
    cameraEnabled: Boolean,
    onToggleCamera: (Boolean) -> Unit,
    onLaunchSmb3: () -> Unit,
    onDismiss: () -> Unit
) {
    val matchState by OnlineTurnMatchManager.state.collectAsStateWithLifecycle()
    val supabaseGames by SupabaseGamesRepository.gamesList.collectAsStateWithLifecycle()
    val smb3Available = remember(supabaseGames) { findSmb3Game(supabaseGames) != null }

    var joinCodeInput by remember { mutableStateOf("") }
    var joinError by remember { mutableStateOf<String?>(null) }

    val hostCreateFocusReq = remember { FocusRequester() }
    val joinInputFocusReq = remember { FocusRequester() }
    val joinBtnFocusReq = remember { FocusRequester() }
    val cameraToggleFocusReq = remember { FocusRequester() }
    val launchFocusReq = remember { FocusRequester() }
    val leaveFocusReq = remember { FocusRequester() }
    val closeFocusReq = remember { FocusRequester() }

    LaunchedEffect(matchState.isInMatch) {
        delay(80)
        if (matchState.isInMatch) {
            if (matchState.role == MatchRole.HOST_MARIO) {
                runCatching { launchFocusReq.requestFocus() }
            } else {
                runCatching { cameraToggleFocusReq.requestFocus() }
            }
        } else {
            runCatching { hostCreateFocusReq.requestFocus() }
        }
    }

    BackHandler { onDismiss() }

    DisposableEffect(Unit) {
        val restorer = {
            if (matchState.isInMatch) {
                runCatching { launchFocusReq.requestFocus() }.isSuccess ||
                    runCatching { closeFocusReq.requestFocus() }.isSuccess
            } else {
                runCatching { hostCreateFocusReq.requestFocus() }.isSuccess
            }
        }
        InputModeController.currentFocusRestorer = restorer
        onDispose {
            if (InputModeController.currentFocusRestorer === restorer) {
                InputModeController.currentFocusRestorer = null
            }
        }
    }

    fun submitJoinCode() {
        val cleaned = joinCodeInput.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (cleaned.length < 4) {
            joinError = "Introduce el código de 6 letras de Casa 1"
            return
        }
        joinError = null
        OnlineTurnMatchManager.joinMatch(cleaned)
    }

    CompositionLocalProvider(LocalDashboardFocusEnabled provides true) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(260f)
                .background(Color(0x88040812))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val u = min(maxWidth.value / 1920f, maxHeight.value / 1080f).coerceAtLeast(0.32f)
            val s = remember(u) { StageScale(u) }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(s.dp(14f)),
                modifier = Modifier
                    .width(s.dp(760f))
                    .heightIn(max = maxHeight * 0.92f)
                    .shadow(s.dp(28f), RoundedCornerShape(s.dp(38f)))
                    .clip(RoundedCornerShape(s.dp(38f)))
                    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFDCE7FA))))
                    .clickable(enabled = false) {}
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = s.dp(40f), vertical = s.dp(30f))
                    .testTag("online_turn_match_dialog")
            ) {
                // Header Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFF16A34A))))
                        .padding(horizontal = s.dp(18f), vertical = s.dp(7f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = "Modo 2 Casas",
                        tint = Color.White,
                        modifier = Modifier.size(s.dp(20f))
                    )
                    Text(
                        text = "FASE 1 · MODO 2 CASAS ONLINE",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(16f),
                            color = Color.White
                        )
                    )
                }

                Text(
                    text = "SUPER MARIO BROS. 3 (NES)",
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(34f),
                        color = Color(0xFF1D2A44)
                    )
                )

                Text(
                    text = "Misma partida real compartida: cuando Mario pierde turno, el Save State exacto viaja a Casa 2 para Luigi con retransmisión de pantalla y las dos cámaras en directo.",
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = s.sp(18f),
                        color = Color(0xFF4B5A78)
                    )
                )

                if (!matchState.isInMatch) {
                    // HOST CARD (MARIO - CASA 1)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(s.dp(24f)))
                            .background(Color.White.copy(alpha = 0.9f))
                            .border(s.dp(2f), Color(0xFFFCA5A5), RoundedCornerShape(s.dp(24f)))
                            .padding(s.dp(20f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(10f))
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(s.dp(42f))
                                        .clip(CircleShape)
                                        .background(Color(0xFFDC2626))
                                ) {
                                    Text(
                                        text = "M",
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(22f),
                                            color = Color.White
                                        )
                                    )
                                }
                                Column {
                                    Text(
                                        text = "CASA 1 · SER ANFITRIÓN (MARIO)",
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(20f),
                                            color = Color(0xFF1D2A44)
                                        )
                                    )
                                    Text(
                                        text = "Genera un código de sala y pásalo a tu amigo",
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = s.sp(16f),
                                            color = Color(0xFF64748B)
                                        )
                                    )
                                }
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C))))
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = joinInputFocusReq
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                    }
                                    .dashboardFocusable(
                                        accentColor = palette.a1,
                                        cornerRadius = s.dp(28f),
                                        focusRequester = hostCreateFocusReq,
                                        onClick = {
                                            val code = OnlineTurnMatchManager.generateMatchCode()
                                            OnlineTurnMatchManager.hostMatch(code)
                                        }
                                    )
                                    .padding(horizontal = s.dp(22f), vertical = s.dp(10f))
                                    .testTag("btn_host_online_match")
                            ) {
                                Text(
                                    text = "CREAR SALA",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(19f),
                                        color = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // GUEST CARD (LUIGI - CASA 2)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(s.dp(24f)))
                            .background(Color.White.copy(alpha = 0.9f))
                            .border(s.dp(2f), Color(0xFF86EFAC), RoundedCornerShape(s.dp(24f)))
                            .padding(s.dp(20f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f))
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(s.dp(42f))
                                    .clip(CircleShape)
                                    .background(Color(0xFF16A34A))
                            ) {
                                Text(
                                    text = "L",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(22f),
                                        color = Color.White
                                    )
                                )
                            }
                            Column {
                                Text(
                                    text = "CASA 2 · UNIRSE A SALA (LUIGI)",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(20f),
                                        color = Color(0xFF1D2A44)
                                    )
                                )
                                Text(
                                    text = "Escribe el código de 6 letras que creó Casa 1",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = s.sp(16f),
                                        color = Color(0xFF64748B)
                                    )
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { raw ->
                                    joinCodeInput = raw.uppercase().replace(Regex("[^A-Z0-9]"), "").take(6)
                                    joinError = null
                                },
                                placeholder = {
                                    Text(
                                        text = "EJ: AB7K2M",
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = s.sp(20f),
                                            color = Color(0xFF94A3B8)
                                        )
                                    )
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(22f),
                                    color = Color(0xFF1D2A44)
                                ),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submitJoinCode() }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF16A34A),
                                    unfocusedBorderColor = Color(0xFFCBD5E1),
                                    focusedContainerColor = Color(0xFFF8FAFC),
                                    unfocusedContainerColor = Color(0xFFF8FAFC)
                                ),
                                shape = RoundedCornerShape(s.dp(16f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(joinInputFocusReq)
                                    .focusProperties {
                                        up = hostCreateFocusReq
                                        down = closeFocusReq
                                        left = FocusRequester.Cancel
                                        right = joinBtnFocusReq
                                    }
                                    .testTag("input_join_match_code")
                            )

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFF22C55E), Color(0xFF15803D))))
                                    .focusProperties {
                                        up = hostCreateFocusReq
                                        down = closeFocusReq
                                        left = joinInputFocusReq
                                        right = FocusRequester.Cancel
                                    }
                                    .dashboardFocusable(
                                        accentColor = palette.a1,
                                        cornerRadius = s.dp(28f),
                                        focusRequester = joinBtnFocusReq,
                                        onClick = { submitJoinCode() }
                                    )
                                    .padding(horizontal = s.dp(24f), vertical = s.dp(12f))
                                    .testTag("btn_join_online_match")
                            ) {
                                Text(
                                    text = "UNIRSE",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(19f),
                                        color = Color.White
                                    )
                                )
                            }
                        }

                        joinError?.let { err ->
                            Text(
                                text = err,
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = s.sp(15f),
                                    color = Color(0xFFDC2626)
                                )
                            )
                        }
                    }
                } else {
                    // ACTIVE ROOM PANEL
                    val isHost = matchState.role == MatchRole.HOST_MARIO
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(s.dp(12f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(s.dp(26f)))
                            .background(Color.White.copy(alpha = 0.94f))
                            .border(
                                s.dp(2.5f),
                                if (isHost) Color(0xFFEF4444) else Color(0xFF22C55E),
                                RoundedCornerShape(s.dp(26f))
                            )
                            .padding(s.dp(22f))
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isHost) Color(0xFFDC2626) else Color(0xFF16A34A))
                                    .padding(horizontal = s.dp(14f), vertical = s.dp(6f))
                            ) {
                                Text(
                                    text = if (isHost) "TÚ ERES: MARIO (CASA 1)" else "TÚ ERES: LUIGI (CASA 2)",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(16f),
                                        color = Color.White
                                    )
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFF1F5F9))
                                    .border(s.dp(1.5f), Color(0xFFCBD5E1), CircleShape)
                                    .padding(horizontal = s.dp(14f), vertical = s.dp(6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = "Estado servidor",
                                    tint = if (matchState.isConnected) Color(0xFF16A34A) else Color(0xFFD97706),
                                    modifier = Modifier.size(s.dp(16f))
                                )
                                Text(
                                    text = if (matchState.peerConnected) {
                                        if (isHost) "Casa 2 conectada" else "Casa 1 conectada"
                                    } else {
                                        if (matchState.isConnected) "Esperando otra casa…" else "Conectando…"
                                    },
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = s.sp(15f),
                                        color = if (matchState.peerConnected) Color(0xFF15803D) else Color(0xFF475569)
                                    )
                                )
                            }
                        }

                        // Huge Match Code Pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(s.dp(20f)))
                                .background(Color(0xFF0F172A))
                                .padding(horizontal = s.dp(28f), vertical = s.dp(12f))
                        ) {
                            Text(
                                text = "CÓDIGO SALA:",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = s.sp(18f),
                                    color = Color(0xFF94A3B8)
                                )
                            )
                            Text(
                                text = matchState.matchCode,
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(34f),
                                    letterSpacing = s.sp(4f),
                                    color = Color(0xFFFACC15)
                                ),
                                modifier = Modifier.testTag("text_online_match_code")
                            )
                        }

                        Text(
                            text = matchState.statusBanner.ifBlank { "Sala lista para jugar" },
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = s.sp(17f),
                                color = Color(0xFF334155)
                            )
                        )

                        // Quick Camera Toggle + Regenerate/Leave row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .background(if (cameraEnabled) Color(0xFFE7F6EA) else Color(0xFFF1F5F9))
                                    .border(
                                        s.dp(1.5f),
                                        if (cameraEnabled) Color(0xFF22C55E) else Color(0xFFCBD5E1),
                                        CircleShape
                                    )
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = if (isHost || matchState.peerInGame) launchFocusReq else leaveFocusReq
                                        left = FocusRequester.Cancel
                                        right = leaveFocusReq
                                    }
                                    .dashboardFocusable(
                                        accentColor = palette.a1,
                                        cornerRadius = s.dp(24f),
                                        focusRequester = cameraToggleFocusReq,
                                        onClick = { onToggleCamera(!cameraEnabled) }
                                    )
                                    .padding(horizontal = s.dp(16f), vertical = s.dp(8f))
                                    .testTag("btn_match_toggle_camera")
                            ) {
                                Icon(
                                    imageVector = if (cameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                    contentDescription = "Activar cámaras en directo",
                                    tint = if (cameraEnabled) Color(0xFF15803D) else Color(0xFF475569),
                                    modifier = Modifier.size(s.dp(18f))
                                )
                                Text(
                                    text = if (cameraEnabled) "Cámaras: ON" else "Cámaras: OFF",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(16f),
                                        color = if (cameraEnabled) Color(0xFF15803D) else Color(0xFF475569)
                                    )
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFEE2E2))
                                    .border(s.dp(1.5f), Color(0xFFFCA5A5), CircleShape)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = if (isHost || matchState.peerInGame) launchFocusReq else closeFocusReq
                                        left = cameraToggleFocusReq
                                        right = FocusRequester.Cancel
                                    }
                                    .dashboardFocusable(
                                        accentColor = palette.a1,
                                        cornerRadius = s.dp(24f),
                                        focusRequester = leaveFocusReq,
                                        onClick = { OnlineTurnMatchManager.leaveMatch() }
                                    )
                                    .padding(horizontal = s.dp(16f), vertical = s.dp(8f))
                                    .testTag("btn_leave_online_match")
                            ) {
                                Text(
                                    text = "Salir de sala",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(16f),
                                        color = Color(0xFFB91C1C)
                                    )
                                )
                            }
                        }

                        // Host / Guest Launch Action
                        if (isHost || matchState.peerInGame) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF22C55E), Color(0xFF16A34A))
                                        )
                                    )
                                    .focusProperties {
                                        up = cameraToggleFocusReq
                                        down = closeFocusReq
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                    }
                                    .dashboardFocusable(
                                        accentColor = palette.a1,
                                        cornerRadius = s.dp(28f),
                                        focusRequester = launchFocusReq,
                                        onClick = { onLaunchSmb3() }
                                    )
                                    .padding(horizontal = s.dp(24f), vertical = s.dp(12f))
                                    .testTag("btn_launch_smb3_match")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Jugar Super Mario Bros 3",
                                    tint = Color.White,
                                    modifier = Modifier.size(s.dp(24f))
                                )
                                Spacer(modifier = Modifier.width(s.dp(8f)))
                                Text(
                                    text = if (isHost) "JUGAR SUPER MARIO BROS. 3" else "ENTRAR A LA PARTIDA DE MARIO 3",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(20f),
                                        color = Color.White
                                    )
                                )
                            }

                            Text(
                                text = "Consejo: en la pantalla de título elige \"2 PLAYER GAME\". Al perder Mario una vida o al pulsar PASAR TURNO, la partida salta directo a Casa 2.",
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = s.sp(15f),
                                    color = Color(0xFF64748B)
                                )
                            )
                        } else {
                            Text(
                                text = if (smb3Available) {
                                    "Cuando Casa 1 pulse Jugar, esta TV abrirá Super Mario Bros. 3 automáticamente."
                                } else {
                                    "Conectado a Casa 1 · Esperando a que Mario lance Super Mario Bros. 3…"
                                },
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = s.sp(17f),
                                    color = Color(0xFF15803D)
                                )
                            )
                        }
                    }
                }

                // Close button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(s.dp(56f))
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.a1, palette.a2)))
                        .focusProperties {
                            up = when {
                                matchState.isInMatch && (matchState.role == MatchRole.HOST_MARIO || matchState.peerInGame) -> launchFocusReq
                                matchState.isInMatch -> cameraToggleFocusReq
                                else -> joinInputFocusReq
                            }
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        }
                        .dashboardFocusable(
                            accentColor = palette.a1,
                            cornerRadius = s.dp(28f),
                            focusRequester = closeFocusReq,
                            onClick = onDismiss
                        )
                        .padding(horizontal = s.dp(36f))
                        .testTag("btn_close_online_match")
                ) {
                    Text(
                        text = "Cerrar",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(22f),
                            color = Color.White
                        )
                    )
                }
            }
        }
    }
}
