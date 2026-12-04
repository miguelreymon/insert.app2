package com.example.speedrun

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.PanelDark
import com.example.ui.theme.PressStart2PFontFamily
import com.example.ui.theme.RetroBlack
import com.example.ui.theme.RetroGreen
import com.example.ui.theme.RetroRed
import com.example.ui.theme.RetroWhite
import com.example.ui.theme.RetroYellow
import com.example.ui.theme.TextDim
import com.example.ui.theme.TextInk
import kotlinx.coroutines.delay

@Composable
fun SpeedrunOverlay(
    modifier: Modifier = Modifier,
    initialAttempt: Int = 1,
    kingTimeMs: Long = 48320L, // 00:48.32 (Rey Leo)
    hasSavedState: Boolean = false,
    onSaveCurrentState: () -> Boolean,
    onRestartRun: () -> Unit,
    onAbandon: () -> Unit
) {
    val context = LocalContext.current
    var attemptCount by remember { mutableIntStateOf(initialAttempt) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var isPaused by remember { mutableStateOf(false) }
    var isCompleted by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var challengeCode by remember { mutableStateOf(SpeedrunManager.generateChallengeCode()) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    // Progress along level 1-1: approximated with timer pace (completes in ~40-50s)
    val progress = remember(elapsedMs, isCompleted) {
        if (isCompleted) 1.0f
        else (elapsedMs.toFloat() / 45000f).coerceIn(0.04f, 0.98f)
    }

    // King target pacing at current level progress:
    // How much time King Leo had at this equivalent distance:
    val kingExpectedTimeAtProgress = (progress * kingTimeMs).toLong()
    val isAheadOfKing = elapsedMs <= kingExpectedTimeAtProgress
    val deltaMs = elapsedMs - kingExpectedTimeAtProgress

    // Timer loop
    LaunchedEffect(isPaused, isCompleted) {
        if (!isPaused && !isCompleted) {
            val startTime = System.currentTimeMillis() - elapsedMs
            while (true) {
                elapsedMs = System.currentTimeMillis() - startTime
                delay(30)
            }
        }
    }

    // Auto-dismiss transient toast
    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2800)
            toastMessage = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("speedrun_hud_overlay")
    ) {
        // =====================================================================
        // TOP SECTION: Left Card + Center Pill + Right Card
        // =====================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // -----------------------------------------------------------------
            // Top Left Card (matches screenshot)
            // -----------------------------------------------------------------
            Box(
                modifier = Modifier
                    .background(
                        color = Color(0xFF1B232F).copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .border(
                        width = 1.5.dp,
                        color = Color(0xFF2C3848),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .testTag("speedrun_timer_card")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Header: ⚡ SPEEDRUN in arcade yellow
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "⚡",
                            fontSize = 12.sp,
                            color = RetroYellow
                        )
                        Text(
                            text = "SPEEDRUN",
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 10.sp,
                                color = RetroYellow,
                                letterSpacing = 1.sp
                            )
                        )
                    }

                    // Pixelated Digital Clock: 00:31.07
                    Text(
                        text = SpeedrunManager.formatTime(elapsedMs),
                        style = TextStyle(
                            fontFamily = PressStart2PFontFamily,
                            fontSize = 22.sp,
                            color = Color.White,
                            letterSpacing = 2.sp
                        ),
                        modifier = Modifier.testTag("speedrun_clock_text")
                    )

                    // Line 1: Rey Leo 00:48.32
                    Text(
                        text = "Rey Leo ${SpeedrunManager.formatTime(kingTimeMs)}",
                        style = TextStyle(
                            fontFamily = NunitoFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFCBD5E1)
                        )
                    )

                    // Line 2: 3.2 s por delante (green) / por detrás (red)
                    val deltaFormatted = SpeedrunManager.formatDeltaSeconds(deltaMs)
                    val deltaText = if (isAheadOfKing) "$deltaFormatted s por delante" else "$deltaFormatted s por detrás"
                    val deltaColor = if (isAheadOfKing) Color(0xFF00E676) else Color(0xFFFF5252)

                    Text(
                        text = deltaText,
                        style = TextStyle(
                            fontFamily = NunitoFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = deltaColor
                        ),
                        modifier = Modifier.testTag("speedrun_delta_text")
                    )
                }
            }

            // -----------------------------------------------------------------
            // Floating Center Pill (matches screenshot)
            // -----------------------------------------------------------------
            Box(
                modifier = Modifier
                    .background(
                        color = if (isAheadOfKing) Color(0xFFFFB703) else Color(0xFFFF7043),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .testTag("speedrun_king_pill"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isAheadOfKing) "👑" else "⚠️",
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (isAheadOfKing) "Vas por delante del rey" else "Aviso: Vas por detrás del rey",
                        style = TextStyle(
                            fontFamily = NunitoFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = RetroBlack
                        )
                    )
                }
            }

            // -----------------------------------------------------------------
            // Top Right Card (matches screenshot)
            // -----------------------------------------------------------------
            Box(
                modifier = Modifier
                    .background(
                        color = Color(0xFF1B232F).copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .border(
                        width = 1.5.dp,
                        color = Color(0xFF2C3848),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .testTag("speedrun_life_card"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = "❤️", fontSize = 14.sp)
                        Text(
                            text = "1 VIDA",
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 11.sp,
                                color = Color.White
                            )
                        )
                    }
                    Text(
                        text = "Intento $attemptCount",
                        style = TextStyle(
                            fontFamily = NunitoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFA0AEC0)
                        )
                    )
                }
            }
        }

        // =====================================================================
        // TRANSIENT NOTIFICATION TOAST
        // =====================================================================
        if (toastMessage != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xFF0F172A).copy(alpha = 0.95f), RoundedCornerShape(10.dp))
                    .border(2.dp, RetroYellow, RoundedCornerShape(10.dp))
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Text(
                    text = toastMessage ?: "",
                    style = TextStyle(
                        fontFamily = PressStart2PFontFamily,
                        fontSize = 10.sp,
                        color = RetroYellow,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }

        // =====================================================================
        // BOTTOM PROGRESS & CONTROLS BAR (matches screenshot)
        // =====================================================================
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .background(
                    color = Color(0xFF161B22).copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp)
                )
                .border(
                    width = 1.5.dp,
                    color = Color(0xFF2D3748),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("speedrun_bottom_bar")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Level Label: Nivel 1-1
                Text(
                    text = "Nivel 1-1",
                    style = TextStyle(
                        fontFamily = NunitoFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )

                // Central Progress Bar with Crown milestone & Yellow indicator
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    // Gray Track Background
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(Color(0xFF334155), RoundedCornerShape(4.dp))
                    )

                    // Active Green Track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction = progress.coerceIn(0f, 1f))
                            .height(8.dp)
                            .background(Color(0xFF00E676), RoundedCornerShape(4.dp))
                    )

                    // King's milestone position icon (around 75% of the level)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = "👑",
                            fontSize = 12.sp,
                            modifier = Modifier.offset(y = (-14).dp)
                        )
                    }

                    // Player indicator: Yellow Circle Thumb 🟡
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction = progress.coerceIn(0.02f, 0.98f)),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .background(Color(0xFFFFC800), CircleShape)
                                .border(2.dp, Color.Black, CircleShape)
                        )
                    }
                }

                // Buttons Row: Abandonar, Pausa, 🏁 Meta (quick test), 💾 Generar Speedrunner
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // (Y) Abandonar button (yellow circle badge)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clickable { onAbandon() }
                            .focusable()
                            .padding(4.dp)
                            .testTag("btn_speedrun_abandon")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(Color(0xFFFFB703), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Y",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                        Text(
                            text = "Abandonar",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        )
                    }

                    // (-) Pausa button (white circle badge)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clickable { isPaused = !isPaused }
                            .focusable()
                            .padding(4.dp)
                            .testTag("btn_speedrun_pause")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "-",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                        Text(
                            text = if (isPaused) "Reanudar" else "Pausa",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        )
                    }

                    // 🏁 Meta test button (triggers victory/flag)
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF00E676).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFF00E676), RoundedCornerShape(8.dp))
                            .clickable { isCompleted = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("btn_speedrun_meta")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = "🏁", fontSize = 11.sp)
                            Text(
                                text = "META",
                                style = TextStyle(
                                    fontFamily = PressStart2PFontFamily,
                                    fontSize = 8.sp,
                                    color = Color(0xFF00E676)
                                )
                            )
                        }
                    }

                    // 💾 Generar Speedrunner button (saves exact starting snapshot requested by user)
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF3B82F6).copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFF3B82F6), RoundedCornerShape(8.dp))
                            .clickable {
                                val saved = onSaveCurrentState()
                                toastMessage = if (saved) {
                                    "✓ ¡PUNTO SPEEDRUNNER GUARDADO!\nIniciará directamente desde este instante."
                                } else {
                                    "Esperando carga completa del juego para guardar."
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("btn_speedrun_generate_state")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = "💾", fontSize = 11.sp)
                            Text(
                                text = "PUNTO 1-1",
                                style = TextStyle(
                                    fontFamily = PressStart2PFontFamily,
                                    fontSize = 8.sp,
                                    color = Color(0xFF60A5FA)
                                )
                            )
                        }
                    }
                }
            }
        }

        // =====================================================================
        // VICTORY DIALOG: PANTALLA DE VICTORIA Y RETO A AMIGOS
        // =====================================================================
        if (isCompleted) {
            val isNewPersonalRecord = remember {
                SpeedrunManager.savePersonalBest(context, elapsedMs)
            }
            val beatKing = elapsedMs < kingTimeMs
            val deltaFromKingMs = kotlin.math.abs(elapsedMs - kingTimeMs)
            val deltaFromKingFormatted = SpeedrunManager.formatDeltaSeconds(deltaFromKingMs)

            Dialog(
                onDismissRequest = { /* Modal required */ },
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(min = 440.dp, max = 540.dp)
                        .background(PanelDark, RoundedCornerShape(16.dp))
                        .border(3.dp, if (beatKing) Color(0xFFFFB703) else RetroGreen, RoundedCornerShape(16.dp))
                        .padding(24.dp)
                        .testTag("speedrun_victory_dialog")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Crown & Header
                        Text(
                            text = if (beatKing) "👑 ¡NUEVO REY DEL MUNDO 1-1!" else "🏁 ¡NIVEL 1-1 COMPLETADO!",
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 12.sp,
                                color = if (beatKing) RetroYellow else RetroGreen,
                                textAlign = TextAlign.Center
                            )
                        )

                        // Big Time Display
                        Text(
                            text = SpeedrunManager.formatTime(elapsedMs),
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 26.sp,
                                color = Color.White,
                                letterSpacing = 2.sp
                            )
                        )

                        // Comparison result
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Récord Rey Leo:",
                                        style = TextStyle(fontFamily = NunitoFontFamily, fontSize = 13.sp, color = TextDim)
                                    )
                                    Text(
                                        text = SpeedrunManager.formatTime(kingTimeMs),
                                        style = TextStyle(fontFamily = PressStart2PFontFamily, fontSize = 10.sp, color = Color.White)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (beatKing) "Diferencia:" else "Margen del récord:",
                                        style = TextStyle(fontFamily = NunitoFontFamily, fontSize = 13.sp, color = TextDim)
                                    )
                                    Text(
                                        text = if (beatKing) "-$deltaFromKingFormatted s más rápido 🔥" else "+$deltaFromKingFormatted s",
                                        style = TextStyle(
                                            fontFamily = NunitoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (beatKing) RetroGreen else RetroRed
                                        )
                                    )
                                }
                                if (isNewPersonalRecord) {
                                    Text(
                                        text = "🔥 ¡NUEVO RÉCORD PERSONAL REGISTRADO!",
                                        style = TextStyle(
                                            fontFamily = PressStart2PFontFamily,
                                            fontSize = 8.sp,
                                            color = RetroYellow,
                                            textAlign = TextAlign.Center
                                        ),
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    )
                                }
                            }
                        }

                        // Action Buttons: Reintentar, Retar Amigo, Salir
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 🔥 Reintentar (resets state without reloading ROM)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFFFB703), RoundedCornerShape(8.dp))
                                    .clickable {
                                        attemptCount = SpeedrunManager.incrementAttempts(context)
                                        elapsedMs = 0L
                                        isCompleted = false
                                        isPaused = false
                                        onRestartRun()
                                    }
                                    .padding(vertical = 12.dp)
                                    .testTag("btn_speedrun_retry"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(text = "🔥", fontSize = 14.sp)
                                    Text(
                                        text = "REINTENTAR (INTENTO ${attemptCount + 1})",
                                        style = TextStyle(
                                            fontFamily = PressStart2PFontFamily,
                                            fontSize = 10.sp,
                                            color = RetroBlack
                                        )
                                    )
                                }
                            }

                            // ⚔️ Retar Amigo (generates code and share modal)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF2563EB), RoundedCornerShape(8.dp))
                                    .clickable { showShareDialog = true }
                                    .padding(vertical = 12.dp)
                                    .testTag("btn_speedrun_challenge_friend"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(text = "⚔️", fontSize = 14.sp)
                                    Text(
                                        text = "RETAR A UN AMIGO",
                                        style = TextStyle(
                                            fontFamily = PressStart2PFontFamily,
                                            fontSize = 10.sp,
                                            color = Color.White
                                        )
                                    )
                                }
                            }

                            // 🚪 Salir al Menú
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF1E293B), RoundedCornerShape(8.dp))
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(8.dp))
                                    .clickable { onAbandon() }
                                    .padding(vertical = 10.dp)
                                    .testTag("btn_speedrun_exit"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "SALIR AL MENÚ",
                                    style = TextStyle(
                                        fontFamily = PressStart2PFontFamily,
                                        fontSize = 9.sp,
                                        color = TextDim
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // =====================================================================
        // CHALLENGE SHARE DIALOG (Retar Amigo Modal)
        // =====================================================================
        if (showShareDialog) {
            Dialog(
                onDismissRequest = { showShareDialog = false },
                properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(min = 380.dp, max = 460.dp)
                        .background(PanelDark, RoundedCornerShape(16.dp))
                        .border(2.dp, Color(0xFF2563EB), RoundedCornerShape(16.dp))
                        .padding(22.dp)
                        .testTag("challenge_friend_dialog")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "⚔️ RETO COMPARTIDO",
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 11.sp,
                                color = RetroYellow
                            )
                        )

                        Text(
                            text = "Comparte este código con tus amigos para que jueguen exactamente en el mismo nivel con tu tiempo a batir:",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFFE2E8F0),
                                textAlign = TextAlign.Center
                            )
                        )

                        // Challenge Code Box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                .border(1.5.dp, Color(0xFF3B82F6), RoundedCornerShape(8.dp))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = challengeCode,
                                style = TextStyle(
                                    fontFamily = PressStart2PFontFamily,
                                    fontSize = 18.sp,
                                    color = Color(0xFF60A5FA),
                                    letterSpacing = 4.sp
                                )
                            )
                        }

                        Text(
                            text = "🎮 Reto: Super Mario Bros • Mundo 1-1\n⏱️ Tiempo a batir: ${SpeedrunManager.formatTime(elapsedMs)}",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontSize = 12.sp,
                                color = TextDim,
                                textAlign = TextAlign.Center
                            )
                        )

                        // Copy to Clipboard
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF00E676), RoundedCornerShape(8.dp))
                                .clickable {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText(
                                        "Reto Speedrun",
                                        "🎮 ¡Te reto a superar mi tiempo de ${SpeedrunManager.formatTime(elapsedMs)} en Super Mario Bros (Mundo 1-1)! Código de reto: $challengeCode"
                                    )
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "¡Código copiado al portapapeles!", Toast.LENGTH_SHORT).show()
                                    showShareDialog = false
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = RetroBlack, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "COPIAR RETO",
                                    style = TextStyle(fontFamily = PressStart2PFontFamily, fontSize = 9.sp, color = RetroBlack)
                                )
                            }
                        }

                        // Close
                        Box(
                            modifier = Modifier
                                .clickable { showShareDialog = false }
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "CERRAR",
                                style = TextStyle(fontFamily = PressStart2PFontFamily, fontSize = 8.sp, color = TextDim)
                            )
                        }
                    }
                }
            }
        }
    }
}
