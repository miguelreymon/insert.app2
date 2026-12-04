package com.example.dashboard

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.InputModeController
import com.example.data.SupabaseGamesRepository
import com.example.data.UserProfileManager
import com.example.model.GameInfo
import com.example.sabotage.FAKE_UPCOMING_CHALLENGES
import com.example.sabotage.FakeUpcomingChallenge
import com.example.sabotage.SabotageScoring
import com.example.ui.components.findSmb3Game
import com.example.ui.theme.DosisFontFamily
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.PressStart2PFontFamily
import kotlinx.coroutines.delay

private fun resolveChallengeCoverDrawable(coverAsset: String): Int {
    return when (coverAsset) {
        "res:cover_tekken_2" -> R.drawable.cover_tekken_2
        "res:cover_super_mario_world" -> R.drawable.cover_super_mario_world
        "res:cover_donkey_kong_country" -> R.drawable.cover_donkey_kong_country
        "res:cover_super_metroid" -> R.drawable.cover_super_metroid
        else -> R.drawable.cover_super_mario_world
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardChallengesScreen(
    themeConfig: DashboardThemeConfig,
    isExternalOverlayOpen: Boolean = false,
    externalFocusRestoreTick: Int = 0,
    onClose: () -> Unit,
    onLaunchSmb3Sabotage: (GameInfo?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = themeConfig.palette
    val supabaseGames by SupabaseGamesRepository.gamesList.collectAsStateWithLifecycle()
    val currentProfile by UserProfileManager.currentProfile.collectAsStateWithLifecycle()

    val smb3Game = remember(supabaseGames) { findSmb3Game(supabaseGames) }
    val bestSmb3Score = remember(currentProfile.pin) { SabotageScoring.getBestScore(context) }

    var previewFakeChallenge by remember { mutableStateOf<FakeUpcomingChallenge?>(null) }
    var lastTriggerIdx by remember { mutableIntStateOf(-1) }

    val backBtnReq = remember { FocusRequester() }
    val playBtnReq = remember { FocusRequester() }
    val cardReqs = remember { List(FAKE_UPCOMING_CHALLENGES.size) { FocusRequester() } }
    val modalPlayReq = remember { FocusRequester() }
    val modalCloseReq = remember { FocusRequester() }

    val hasLocalModal = previewFakeChallenge != null
    val focusEnabled = !hasLocalModal && !isExternalOverlayOpen

    BackHandler(enabled = !hasLocalModal && !isExternalOverlayOpen) {
        onClose()
    }

    LaunchedEffect(Unit) {
        if (supabaseGames.isEmpty()) {
            SupabaseGamesRepository.loadGamesFromSupabase()
        }
        delay(140)
        runCatching { playBtnReq.requestFocus() }
    }

    var hadModal by remember { mutableStateOf(false) }
    LaunchedEffect(hasLocalModal) {
        if (hasLocalModal) {
            delay(100)
            runCatching { modalCloseReq.requestFocus() }
        } else if (hadModal && !isExternalOverlayOpen) {
            delay(90)
            val target = if (lastTriggerIdx in cardReqs.indices) cardReqs[lastTriggerIdx] else playBtnReq
            runCatching { target.requestFocus() }
        }
        hadModal = hasLocalModal
    }

    LaunchedEffect(externalFocusRestoreTick) {
        if (externalFocusRestoreTick > 0 && !hasLocalModal) {
            delay(90)
            runCatching { playBtnReq.requestFocus() }
        }
    }

    DisposableEffect(Unit) {
        InputModeController.currentFocusRestorer = {
            when {
                hasLocalModal -> runCatching { modalCloseReq.requestFocus() }.isSuccess
                else -> runCatching { playBtnReq.requestFocus() }.isSuccess
            }
        }
        onDispose {
            InputModeController.currentFocusRestorer = null
        }
    }

    CompositionLocalProvider(LocalDashboardFocusEnabled provides focusEnabled) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0E1426),
                            Color(0xFF0A0F1D),
                            Color(0xFF070A12)
                        )
                    )
                )
                .testTag("dashboard_challenges_screen")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Top Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC111827))
                                .border(1.5.dp, Color(0x40FFFFFF), CircleShape)
                                .focusProperties {
                                    down = playBtnReq
                                    right = playBtnReq
                                }
                                .dashboardFocusable(
                                    accentColor = palette.a1,
                                    cornerRadius = 24.dp,
                                    focusRequester = backBtnReq,
                                    onClick = onClose
                                )
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                                .testTag("btn_challenges_back")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Volver al inicio",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "VOLVER",
                                    style = TextStyle(
                                        fontFamily = NunitoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = Color.White
                                    )
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "CENTRO DE RETOS · INSERT COINS",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 24.sp,
                                    color = Color.White
                                )
                            )
                            Text(
                                text = "Desafíos arcade con reglas locas y puntuación oficial",
                                style = TextStyle(
                                    fontFamily = NunitoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            )
                        }
                    }

                    // Best SMB3 Sabotage Score Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x33FACC15))
                            .border(1.5.dp, Color(0xFFFACC15), CircleShape)
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = "Récord Sabotajes",
                            tint = Color(0xFFFACC15),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (bestSmb3Score > 0) "RÉCORD SMB3: $bestSmb3Score PTS" else "RÉCORD SMB3: SIN MARCA",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = Color(0xFFFEF08A)
                            )
                        )
                    }
                }

                // =============================================================
                // Featured Hero Banner: Super Mario Bros. 3 · Modo Sabotajes
                // =============================================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(24.dp, RoundedCornerShape(26.dp))
                        .clip(RoundedCornerShape(26.dp))
                        .border(2.dp, Color(0xFFF59E0B).copy(alpha = 0.85f), RoundedCornerShape(26.dp))
                ) {
                    // Generated chaos backdrop image
                    Image(
                        painter = painterResource(id = R.drawable.img_sabotage_hero_bg),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )

                    // Rich directional scrim for legibility
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to Color(0xED0B0E18),
                                    0.55f to Color(0xD90E1322),
                                    1.0f to Color(0x9E14182B)
                                )
                            )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: SMB3 Game Box Cover Card
                        Box(
                            modifier = Modifier
                                .width(172.dp)
                                .aspectRatio(0.74f)
                                .shadow(18.dp, RoundedCornerShape(18.dp))
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF1E293B))
                                .border(2.dp, Color(0xFFFACC15), RoundedCornerShape(18.dp))
                        ) {
                            if (!smb3Game?.coverUrl.isNullOrBlank()) {
                                DashboardImage(
                                    source = smb3Game?.coverUrl,
                                    contentDescription = "Carátula Super Mario Bros. 3",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFFF59E0B), Color(0xFFB91C1C))
                                            )
                                        )
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "SUPER\nMARIO\nBROS. 3",
                                        style = TextStyle(
                                            fontFamily = PressStart2PFontFamily,
                                            fontSize = 13.sp,
                                            color = Color.White
                                        )
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xE6DC2626))
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "NES · ACTIVO",
                                    style = TextStyle(
                                        fontFamily = NunitoFontFamily,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 10.sp,
                                        color = Color.White
                                    )
                                )
                            }
                        }

                        // Right: Explanations, Effect Badges & Launch CTA
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFFFACC15))
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "⚡ RETO DESTACADO · CROWD CONTROL",
                                        style = TextStyle(
                                            fontFamily = NunitoFontFamily,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 11.sp,
                                            color = Color(0xFF1F1402)
                                        )
                                    )
                                }
                                Text(
                                    text = "SUPER MARIO BROS. 3",
                                    style = TextStyle(
                                        fontFamily = NunitoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = Color(0xFFFDE047)
                                    )
                                )
                            }

                            Text(
                                text = "MODO SABOTAJES EN DIRECTO",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 32.sp,
                                    color = Color.White
                                )
                            )

                            Text(
                                text = "Cada 9–12 segundos el sistema lanza un sabotaje aleatorio sobre tu partida: pantalla bocabajo, apagón con linterna móvil, lluvia de confeti y emojis, blanco y negro CRT, espejo loco o terremoto. ¡Llega a la meta del nivel para recibir tu puntuación y rango Insert Coins!",
                                style = TextStyle(
                                    fontFamily = NunitoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = Color(0xFFE2E8F0)
                                )
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChaosTagChip("🙃 Invertida 5s", Color(0xFFEF4444))
                                ChaosTagChip("🔦 Apagón Linterna", Color(0xFFF59E0B))
                                ChaosTagChip("🎉 Confeti & Emojis", Color(0xFFEC4899))
                                ChaosTagChip("📺 Blanco/Negro CRT", Color(0xFF94A3B8))
                                ChaosTagChip("🌋 Terremoto", Color(0xFFF97316))
                                ChaosTagChip("🪞 Espejo Loco", Color(0xFFA855F7))
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFFFACC15), Color(0xFFF97316))
                                            )
                                        )
                                        .focusProperties {
                                            up = backBtnReq
                                            down = cardReqs.first()
                                        }
                                        .dashboardFocusable(
                                            accentColor = Color(0xFFFACC15),
                                            cornerRadius = 16.dp,
                                            focusScale = 1.05f,
                                            focusRequester = playBtnReq,
                                            onClick = { onLaunchSmb3Sabotage(smb3Game) }
                                        )
                                        .padding(horizontal = 24.dp, vertical = 12.dp)
                                        .testTag("btn_play_smb3_sabotage")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Jugar Modo Sabotajes",
                                            tint = Color(0xFF1E1302),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = "¡JUGAR MODO SABOTAJES!",
                                            style = TextStyle(
                                                fontFamily = PressStart2PFontFamily,
                                                fontSize = 11.sp,
                                                color = Color(0xFF1E1302)
                                            )
                                        )
                                    }
                                }

                                Text(
                                    text = "Llega a la meta del nivel para calcular tu nota Insert Coins",
                                    style = TextStyle(
                                        fontFamily = NunitoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                )
                            }
                        }
                    }
                }

                // =============================================================
                // Upcoming 4 Challenges Section Header
                // =============================================================
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = palette.a1,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "PRÓXIMOS RETOS DE LA TEMPORADA",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = Color.White
                        )
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x26FFFFFF))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "4 DESAFÍOS EN DESARROLLO",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1)
                            )
                        )
                    }
                }

                // 4 Upcoming Challenge Cards Grid/Row
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useTwoColumns = maxWidth < 760.dp
                    if (useTwoColumns) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            FAKE_UPCOMING_CHALLENGES.chunked(2).forEachIndexed { rIdx, pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    pair.forEachIndexed { cIdx, challenge ->
                                        val idx = rIdx * 2 + cIdx
                                        UpcomingChallengeCard(
                                            challenge = challenge,
                                            focusRequester = cardReqs[idx],
                                            upRequester = if (rIdx == 0) playBtnReq else cardReqs[idx - 2],
                                            downRequester = if (rIdx == 0 && idx + 2 < cardReqs.size) cardReqs[idx + 2] else FocusRequester.Cancel,
                                            leftRequester = if (cIdx > 0) cardReqs[idx - 1] else FocusRequester.Cancel,
                                            rightRequester = if (cIdx == 0 && idx + 1 < cardReqs.size) cardReqs[idx + 1] else FocusRequester.Cancel,
                                            onClick = {
                                                lastTriggerIdx = idx
                                                previewFakeChallenge = challenge
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            FAKE_UPCOMING_CHALLENGES.forEachIndexed { idx, challenge ->
                                UpcomingChallengeCard(
                                    challenge = challenge,
                                    focusRequester = cardReqs[idx],
                                    upRequester = playBtnReq,
                                    downRequester = FocusRequester.Cancel,
                                    leftRequester = if (idx > 0) cardReqs[idx - 1] else FocusRequester.Cancel,
                                    rightRequester = if (idx < cardReqs.lastIndex) cardReqs[idx + 1] else FocusRequester.Cancel,
                                    onClick = {
                                        lastTriggerIdx = idx
                                        previewFakeChallenge = challenge
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // =================================================================
            // Preview Modal for the 4 Upcoming ("Fake") Challenges
            // =================================================================
            previewFakeChallenge?.let { item ->
                BackHandler { previewFakeChallenge = null }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC04060D))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { previewFakeChallenge = null }
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF111827))
                            .border(2.dp, item.accentStart, RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { }
                            .padding(24.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(id = resolveChallengeCoverDrawable(item.coverAsset)),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 96.dp, height = 124.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.5.dp, item.accentStart, RoundedCornerShape(14.dp))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(item.accentStart.copy(alpha = 0.25f))
                                        .border(1.dp, item.accentStart, CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${item.consoleBadge} · ${item.modeBadge}",
                                        style = TextStyle(
                                            fontFamily = NunitoFontFamily,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 11.sp,
                                            color = Color.White
                                        )
                                    )
                                }
                                Text(
                                    text = item.title,
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 22.sp,
                                        color = Color.White
                                    )
                                )
                                Text(
                                    text = item.description,
                                    style = TextStyle(
                                        fontFamily = NunitoFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = Color(0xFFCBD5E1)
                                    )
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x660B0F1A))
                                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "🎯 Objetivo del reto: ${item.objective}",
                                style = TextStyle(
                                    fontFamily = NunitoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = Color(0xFFFDE047)
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompositionLocalProvider(LocalDashboardFocusEnabled provides true) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFFACC15))
                                        .focusProperties { right = modalCloseReq }
                                        .dashboardFocusable(
                                            accentColor = Color(0xFFFACC15),
                                            cornerRadius = 14.dp,
                                            focusRequester = modalPlayReq,
                                            onClick = {
                                                previewFakeChallenge = null
                                                onLaunchSmb3Sabotage(smb3Game)
                                            }
                                        )
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "PROBAR SMB3 SABOTAJES",
                                        style = TextStyle(
                                            fontFamily = NunitoFontFamily,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.sp,
                                            color = Color(0xFF1F1402)
                                        )
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF1E293B))
                                        .focusProperties { left = modalPlayReq }
                                        .dashboardFocusable(
                                            accentColor = Color.White,
                                            cornerRadius = 14.dp,
                                            focusRequester = modalCloseReq,
                                            onClick = { previewFakeChallenge = null }
                                        )
                                        .padding(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "CERRAR",
                                        style = TextStyle(
                                            fontFamily = NunitoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            color = Color.White
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChaosTagChip(
    label: String,
    accent: Color
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent.copy(alpha = 0.65f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = NunitoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                color = Color.White
            )
        )
    }
}

@Composable
private fun UpcomingChallengeCard(
    challenge: FakeUpcomingChallenge,
    focusRequester: FocusRequester,
    upRequester: FocusRequester,
    downRequester: FocusRequester,
    leftRequester: FocusRequester,
    rightRequester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(challenge.accentStart.copy(alpha = 0.22f), Color(0xFF0E1423))
                )
            )
            .border(1.5.dp, Color(0x28FFFFFF), RoundedCornerShape(20.dp))
            .focusProperties {
                up = upRequester
                down = downRequester
                left = leftRequester
                right = rightRequester
            }
            .dashboardFocusable(
                accentColor = challenge.accentStart,
                cornerRadius = 20.dp,
                focusScale = 1.04f,
                focusRequester = focusRequester,
                onClick = onClick
            )
            .padding(14.dp)
            .testTag("upcoming_challenge_${challenge.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = resolveChallengeCoverDrawable(challenge.coverAsset)),
                contentDescription = challenge.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 66.dp, height = 88.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.5.dp, challenge.accentStart.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Próximamente",
                        tint = Color(0xFFFDE047),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = challenge.modeBadge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = NunitoFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp,
                            color = Color(0xFFFDE047)
                        )
                    )
                }

                Text(
                    text = challenge.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = Color.White
                    )
                )

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(challenge.accentStart.copy(alpha = 0.25f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = challenge.consoleBadge,
                        style = TextStyle(
                            fontFamily = NunitoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = Color.White
                        )
                    )
                }
            }
        }

        Text(
            text = challenge.description,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = NunitoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Color(0xFFCBD5E1)
            )
        )

        Text(
            text = "🎯 ${challenge.objective}",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = NunitoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                color = Color(0xFF93C5FD)
            )
        )
    }
}
