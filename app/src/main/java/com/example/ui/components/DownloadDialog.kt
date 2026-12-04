package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.getGameInfo
import com.example.ui.theme.LineBorder
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.PanelDark
import com.example.ui.theme.PressStart2PFontFamily
import com.example.ui.theme.RetroBlack
import com.example.ui.theme.RetroBlue
import com.example.ui.theme.RetroGreen
import com.example.ui.theme.RetroWhite
import com.example.ui.theme.RetroYellow
import com.example.ui.theme.TextDim
import com.example.ui.theme.TextInk
import kotlinx.coroutines.delay

@Composable
fun DownloadDialog(
    gameTitle: String,
    systemName: String,
    isAlreadyInstalled: Boolean,
    onInstallCompleted: (String) -> Unit,
    onPlayGame: (String) -> Unit,
    onPlaySpeedrun: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val gameInfo = remember(gameTitle) { getGameInfo(gameTitle, systemName) }
    val isDownloadedOnDisk = remember(gameTitle) {
        isAlreadyInstalled || com.example.data.RomManager.isRomDownloaded(context, gameInfo)
    }

    var isInstalling by remember { mutableStateOf(!isDownloadedOnDisk) }
    var progress by remember { mutableFloatStateOf(if (isDownloadedOnDisk) 100f else 0f) }
    var isCompleted by remember { mutableStateOf(isDownloadedOnDisk) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var downloadAttempt by remember { mutableStateOf(0) }
    var messageText by remember {
        mutableStateOf(
            if (isDownloadedOnDisk)
                "✓ ROM REAL INSTALADA EN MEMORIA. Pulsa A para ejecutar el juego."
            else
                "Descargando ROM real (${gameInfo.fileSize})…"
        )
    }

    val playButtonFocusRequester = remember { FocusRequester() }
    val closeButtonFocusRequester = remember { FocusRequester() }

    BackHandler {
        onDismiss()
    }

    // Real ROM download
    LaunchedEffect(gameTitle, downloadAttempt) {
        if (!isDownloadedOnDisk || downloadAttempt > 0) {
            progress = 0f
            isCompleted = false
            isInstalling = true
            downloadError = null
            messageText = "Descargando ROM real (${gameInfo.fileSize})…"

            val result = com.example.data.RomManager.downloadRom(context, gameInfo) { p ->
                progress = p
            }

            if (result.isSuccess) {
                isCompleted = true
                isInstalling = false
                downloadError = null
                onInstallCompleted(gameTitle)
                messageText = "✓ ROM real lista (${result.getOrNull()?.name ?: gameInfo.romFileName}). Pulsa A para ejecutar el juego."
                try {
                    playButtonFocusRequester.requestFocus()
                } catch (_: Exception) {}
            } else {
                isInstalling = false
                isCompleted = false
                val errMsg = result.exceptionOrNull()?.message ?: "Error al descargar la ROM"
                downloadError = errMsg
                messageText = "⚠ Error al descargar: $errMsg"
            }
        } else {
            try {
                playButtonFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.8f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clickable(enabled = false) {}
                    .widthIn(min = 440.dp, max = 560.dp)
                    .background(PanelDark)
                    .border(width = 4.dp, color = RetroYellow, shape = RectangleShape)
                    .padding(22.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header: Game Title
                    Text(
                        text = gameTitle,
                        style = TextStyle(
                            fontFamily = PressStart2PFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = TextInk
                        ),
                        modifier = Modifier.testTag("dialog_game_title")
                    )

                    // Badges: System, Genre, Year, Size
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(RetroYellow)
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = gameInfo.system,
                                style = TextStyle(
                                    fontFamily = PressStart2PFontFamily,
                                    fontSize = 8.sp,
                                    color = RetroBlack
                                )
                            )
                        }

                        Text(
                            text = "${gameInfo.genre} • ${gameInfo.year} • ${gameInfo.fileSize}",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontSize = 12.sp,
                                color = TextDim
                            )
                        )

                        if (gameInfo.romUrl != null) {
                            Box(
                                modifier = Modifier
                                    .background(RetroGreen.copy(alpha = 0.2f), shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                    .border(1.dp, RetroGreen, androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (gameInfo.romUrl.contains("supabase")) "SUPABASE STORAGE" else "ROM SUPABASE",
                                    style = TextStyle(
                                        fontFamily = PressStart2PFontFamily,
                                        fontSize = 7.sp,
                                        color = RetroGreen
                                    )
                                )
                            }
                        }
                    }

                    // Description text
                    Text(
                        text = gameInfo.description,
                        style = TextStyle(
                            fontFamily = NunitoFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = TextInk
                        )
                    )

                    // Striped Progress Bar
                    val animatedProgress by animateFloatAsState(targetValue = progress, label = "progress")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(RetroBlack)
                            .border(width = 3.dp, color = RetroWhite, shape = RectangleShape)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val fillWidth = size.width * (animatedProgress / 100f)
                            if (fillWidth > 0f) {
                                val stripePeriod = 12f * density
                                val primaryStripeWidth = 10f * density
                                var x = 0f
                                while (x < fillWidth) {
                                    val currentWidth = minOf(primaryStripeWidth, fillWidth - x)
                                    drawRect(
                                        color = RetroGreen,
                                        topLeft = Offset(x, 0f),
                                        size = Size(currentWidth, size.height)
                                    )
                                    val gapX = x + primaryStripeWidth
                                    if (gapX < fillWidth) {
                                        val gapWidth = minOf(stripePeriod - primaryStripeWidth, fillWidth - gapX)
                                        drawRect(
                                            color = Color(0xFF2B7D28),
                                            topLeft = Offset(gapX, 0f),
                                            size = Size(gapWidth, size.height)
                                        )
                                    }
                                    x += stripePeriod
                                }
                            }
                        }
                    }

                    // Status message & location
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = messageText,
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = when {
                                    downloadError != null -> com.example.ui.theme.RetroRed
                                    isCompleted -> RetroGreen
                                    else -> TextDim
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_message")
                        )
                        Text(
                            text = when {
                                downloadError != null -> "✕ ERROR"
                                isCompleted -> "✓ INSTALADO"
                                else -> "${animatedProgress.toInt()}%"
                            },
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 9.sp,
                                color = when {
                                    downloadError != null -> com.example.ui.theme.RetroRed
                                    isCompleted -> RetroGreen
                                    else -> RetroYellow
                                }
                            ),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }

                    // Action Buttons Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        if (downloadError != null) {
                            var isRetryFocused by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .onFocusChanged { isRetryFocused = it.isFocused }
                                    .background(RetroYellow)
                                    .border(
                                        width = if (isRetryFocused) 4.dp else 3.dp,
                                        color = if (isRetryFocused) RetroWhite else RetroBlack,
                                        shape = RectangleShape
                                    )
                                    .clickable {
                                        com.example.data.RomManager.deleteRom(context, gameInfo)
                                        downloadAttempt++
                                    }
                                    .focusable()
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                                    .testTag("btn_retry_download"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "↻ Reintentar",
                                    style = TextStyle(
                                        fontFamily = PressStart2PFontFamily,
                                        fontSize = 11.sp,
                                        color = RetroBlack
                                    )
                                )
                            }
                        } else {
                            // "▶ Jugar"
                            var isPlayFocused by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .focusRequester(playButtonFocusRequester)
                                    .onFocusChanged { isPlayFocused = it.isFocused }
                                    .alpha(if (isCompleted) 1f else 0.4f)
                                    .background(RetroYellow)
                                    .border(
                                        width = if (isPlayFocused) 4.dp else 3.dp,
                                        color = if (isPlayFocused) RetroWhite else RetroBlack,
                                        shape = RectangleShape
                                    )
                                    .clickable(enabled = isCompleted) {
                                        onPlayGame(gameTitle)
                                    }
                                    .focusable(enabled = isCompleted)
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                                    .testTag("btn_play"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "▶ Jugar",
                                    style = TextStyle(
                                        fontFamily = PressStart2PFontFamily,
                                        fontSize = 11.sp,
                                        color = RetroBlack
                                    )
                                )
                            }
                        }

                        // "⚡ Reto 1-1" (only when Super Mario Bros is present in Supabase)
                        if ((gameTitle.equals("Super Mario Bros", ignoreCase = true) || gameTitle.equals("Super Mario Bros.", ignoreCase = true)) && onPlaySpeedrun != null) {
                            var isSpeedrunFocused by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .onFocusChanged { isSpeedrunFocused = it.isFocused }
                                    .alpha(if (isCompleted) 1f else 0.4f)
                                    .background(Color(0xFFFFB703))
                                    .border(
                                        width = if (isSpeedrunFocused) 4.dp else 3.dp,
                                        color = if (isSpeedrunFocused) RetroWhite else RetroBlack,
                                        shape = RectangleShape
                                    )
                                    .clickable(enabled = isCompleted) {
                                        onPlaySpeedrun(gameTitle)
                                    }
                                    .focusable(enabled = isCompleted)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("btn_play_speedrun"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(text = "⚡", fontSize = 12.sp)
                                    Text(
                                        text = "Reto 1-1",
                                        style = TextStyle(
                                            fontFamily = PressStart2PFontFamily,
                                            fontSize = 11.sp,
                                            color = RetroBlack
                                        )
                                    )
                                }
                            }
                        }

                        // "Cerrar"
                        var isCloseFocused by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .focusRequester(closeButtonFocusRequester)
                                .onFocusChanged { isCloseFocused = it.isFocused }
                                .background(PanelDark)
                                .border(
                                    width = if (isCloseFocused) 4.dp else 3.dp,
                                    color = if (isCloseFocused) RetroYellow else LineBorder,
                                    shape = RectangleShape
                                )
                                .clickable { onDismiss() }
                                .focusable()
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                                .testTag("btn_close"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cerrar",
                                style = TextStyle(
                                    fontFamily = PressStart2PFontFamily,
                                    fontSize = 11.sp,
                                    color = TextInk
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
