package com.example.sabotage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DosisFontFamily
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.PressStart2PFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun SabotageOverlay(
    activeSabotage: ActiveSabotageEvent?,
    mirrorBitmap: ImageBitmap?,
    nextWarningSeconds: Int?,
    elapsedMs: Long,
    sabotagesSurvived: Int,
    lives: Int,
    maxLives: Int,
    world: Int,
    gameScoreGained: Int,
    finalResult: SabotageFinalResult?,
    hasHumanSaboteur: Boolean = false,
    saboteurAmmoRemaining: Int = SabotageType.MAX_PLAYER_SABOTAGES,
    onRetryRun: () -> Unit,
    onExitToChallenges: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeType = activeSabotage?.type

    Box(modifier = modifier.fillMaxSize()) {
        // 1. PixelCopy Mirror Distortion Layer (keeps exact 1:1 game viewport size & aspect ratio)
        if (finalResult == null && activeSabotage != null && activeType != null && activeType.needsPixelMirror) {
            PixelCopySabotageLayer(
                type = activeType,
                mirrorBitmap = mirrorBitmap
            )
        }

        // 2. Native Compose Overlay Effects (Flashlight blackout & Confetti/Emojis)
        if (finalResult == null && activeSabotage != null) {
            when (activeType) {
                SabotageType.FLASHLIGHT -> FlashlightBlackoutLayer(eventId = activeSabotage.id)
                SabotageType.CONFETTI_EMOJIS -> ConfettiAndEmojiStormLayer(eventId = activeSabotage.id)
                SabotageType.EARTHQUAKE -> EarthquakeWarningBorderLayer()
                else -> Unit
            }
        }

        // 3. Cartoon Arcade Top HUD (Sabotajes + Reloj Dorado + Vidas)
        if (finalResult == null) {
            SabotageCartoonHud(
                activeSabotage = activeSabotage,
                nextWarningSeconds = nextWarningSeconds,
                elapsedMs = elapsedMs,
                sabotagesSurvived = sabotagesSurvived,
                lives = lives,
                maxLives = maxLives,
                hasHumanSaboteur = hasHumanSaboteur,
                saboteurAmmoRemaining = saboteurAmmoRemaining
            )
        }

        // 4. End-of-Level Score & Rank Overlay
        AnimatedVisibility(
            visible = finalResult != null,
            enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.92f, animationSpec = tween(260)),
            exit = fadeOut(tween(180))
        ) {
            finalResult?.let { result ->
                SabotageResultOverlay(
                    result = result,
                    onRetry = onRetryRun,
                    onExit = onExitToChallenges
                )
            }
        }
    }
}

@Composable
private fun PixelCopySabotageLayer(
    type: SabotageType,
    mirrorBitmap: ImageBitmap?
) {
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    if (mirrorBitmap == null) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // ContentScale.FillBounds + FilterQuality.None keeps 240p capture razor-sharp with minimal GPU work
        Image(
            bitmap = mirrorBitmap,
            contentDescription = type.title,
            contentScale = ContentScale.FillBounds,
            filterQuality = FilterQuality.None,
            colorFilter = if (type == SabotageType.GRAYSCALE_CRT) grayscaleFilter else null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    when (type) {
                        SabotageType.UPSIDE_DOWN -> rotationZ = 180f
                        SabotageType.MIRROR_WORLD -> scaleX = -1f
                        else -> Unit
                    }
                }
        )

        if (type == SabotageType.GRAYSCALE_CRT) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                var y = 0f
                while (y < size.height) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.28f),
                        topLeft = Offset(0f, y),
                        size = Size(size.width, 2.5f)
                    )
                    y += 8f
                }
            }
        }
    }
}

@Composable
private fun FlashlightBlackoutLayer(eventId: Long) {
    var timeSec by remember(eventId) { mutableFloatStateOf(0f) }
    LaunchedEffect(eventId) {
        val startNs = System.nanoTime()
        while (true) {
            withFrameNanos { frameNs ->
                timeSec = ((frameNs - startNs) / 1_000_000_000f)
            }
        }
    }

    val dark = remember { Color(0xFA030509) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val t = timeSec
        val w = size.width
        val h = size.height
        val cx = w * (0.5f + 0.34f * sin(t * 1.45f) + 0.08f * cos(t * 3.1f))
        val cy = h * (0.52f + 0.28f * cos(t * 1.15f + 0.8f))
        val baseRadius = minOf(w, h) * 0.23f
        val pulseRadius = baseRadius * (1f + 0.06f * sin(t * 7.5f))
        val r = pulseRadius * 1.28f

        val left = (cx - r).coerceIn(0f, w)
        val right = (cx + r).coerceIn(0f, w)
        val top = (cy - r).coerceIn(0f, h)
        val bottom = (cy + r).coerceIn(0f, h)

        if (top > 0f) {
            drawRect(color = dark, topLeft = Offset.Zero, size = Size(w, top))
        }
        if (bottom < h) {
            drawRect(color = dark, topLeft = Offset(0f, bottom), size = Size(w, h - bottom))
        }
        if (left > 0f && bottom > top) {
            drawRect(color = dark, topLeft = Offset(0f, top), size = Size(left, bottom - top))
        }
        if (right < w && bottom > top) {
            drawRect(color = dark, topLeft = Offset(right, top), size = Size(w - right, bottom - top))
        }

        if (right > left && bottom > top) {
            drawRect(
                brush = Brush.radialGradient(
                    0.0f to Color.Transparent,
                    0.58f to Color.Transparent,
                    0.78f to Color(0x4DFDE047),
                    0.96f to dark,
                    1.0f to dark,
                    center = Offset(cx, cy),
                    radius = r
                ),
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top)
            )
        }
    }
}

private data class ConfettiPiece(
    val xFraction: Float,
    val startY: Float,
    val speed: Float,
    val driftFreq: Float,
    val driftAmp: Float,
    val widthPx: Float,
    val heightPx: Float,
    val spinSpeed: Float,
    val color: Color
)

private data class FloatingEmoji(
    val emoji: String,
    val xFraction: Float,
    val startY: Float,
    val speed: Float,
    val swayAmp: Float,
    val scale: Float,
    val rotSpeed: Float
)

@Composable
private fun ConfettiAndEmojiStormLayer(eventId: Long) {
    val confettiColors = remember {
        listOf(
            Color(0xFFEF4444),
            Color(0xFFFACC15),
            Color(0xFF22C55E),
            Color(0xFF38BDF8),
            Color(0xFFEC4899),
            Color(0xFFA855F7)
        )
    }
    val emojisPalette = remember {
        listOf("🍄", "⭐", "🎉", "🔥", "🐢", "🤪", "🪙", "💥", "🎈", "👾")
    }

    val pieces = remember(eventId) {
        val rng = Random(eventId)
        List(36) {
            ConfettiPiece(
                xFraction = rng.nextFloat(),
                startY = rng.nextFloat() * -1.1f,
                speed = 0.28f + rng.nextFloat() * 0.44f,
                driftFreq = 2f + rng.nextFloat() * 3.5f,
                driftAmp = 14f + rng.nextFloat() * 28f,
                widthPx = 10f + rng.nextFloat() * 14f,
                heightPx = 18f + rng.nextFloat() * 20f,
                spinSpeed = 140f + rng.nextFloat() * 260f,
                color = confettiColors[it % confettiColors.size]
            )
        }
    }

    val emojis = remember(eventId) {
        val rng = Random(eventId + 77L)
        List(12) {
            FloatingEmoji(
                emoji = emojisPalette[it % emojisPalette.size],
                xFraction = 0.06f + rng.nextFloat() * 0.88f,
                startY = rng.nextFloat() * -0.9f,
                speed = 0.22f + rng.nextFloat() * 0.30f,
                swayAmp = 18f + rng.nextFloat() * 36f,
                scale = 1.0f + rng.nextFloat() * 0.55f,
                rotSpeed = (rng.nextFloat() - 0.5f) * 180f
            )
        }
    }

    var t by remember(eventId) { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(eventId) {
        val startNs = System.nanoTime()
        while (true) {
            withFrameNanos { frameNs ->
                t = ((frameNs - startNs) / 1_000_000_000f)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val curT = t
            val wPx = size.width
            val hPx = size.height
            pieces.forEach { p ->
                val progress = ((p.startY + curT * p.speed) % 1.25f + 1.25f) % 1.25f - 0.12f
                val px = p.xFraction * wPx + sin(curT * p.driftFreq + p.xFraction * 10f) * p.driftAmp
                val py = progress * hPx
                val angle = curT * p.spinSpeed
                rotate(degrees = angle, pivot = Offset(px, py)) {
                    drawRect(
                        color = p.color,
                        topLeft = Offset(px - p.widthPx / 2f, py - p.heightPx / 2f),
                        size = Size(p.widthPx, p.heightPx)
                    )
                }
            }
        }

        emojis.forEachIndexed { idx, item ->
            Text(
                text = item.emoji,
                fontSize = (30f * item.scale).sp,
                modifier = Modifier
                    .offset {
                        val wPx = containerSize.width.toFloat().coerceAtLeast(1f)
                        val hPx = containerSize.height.toFloat().coerceAtLeast(1f)
                        val curT = t
                        val progress = ((item.startY + curT * item.speed) % 1.25f + 1.25f) % 1.25f - 0.12f
                        val px = (item.xFraction * wPx + cos(curT * 2.1f + idx) * item.swayAmp).roundToInt()
                        val py = (progress * hPx).roundToInt()
                        IntOffset(px, py)
                    }
                    .graphicsLayer {
                        rotationZ = t * item.rotSpeed
                    }
            )
        }
    }
}

@Composable
private fun EarthquakeWarningBorderLayer() {
    val inf = rememberInfiniteTransition(label = "quake_border")
    val alpha by inf.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.70f,
        animationSpec = infiniteRepeatable(tween(150), RepeatMode.Reverse),
        label = "quake_alpha"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .border(6.dp, Color(0xFFF97316).copy(alpha = alpha))
    )
}

@Composable
private fun SabotageCartoonHud(
    activeSabotage: ActiveSabotageEvent?,
    nextWarningSeconds: Int?,
    elapsedMs: Long,
    sabotagesSurvived: Int,
    lives: Int,
    maxLives: Int,
    hasHumanSaboteur: Boolean,
    saboteurAmmoRemaining: Int
) {
    val elapsedSec = (elapsedMs / 1000L).toInt().coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        val isCompact = maxWidth < 680.dp
        val widgetScale = if (isCompact) 0.72f else 1.0f

        // Top Row: Sabotajes Card (Left) + Golden Stopwatch (Center) + Vidas Card (Right)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Left: Sabotajes Counter Panel (679x383 aspect 1.773)
                BoxWithConstraints(
                    modifier = Modifier
                        .height((84f * widgetScale).dp)
                        .aspectRatio(679f / 383f)
                        .testTag("sabotage_hud_telemetry")
                ) {
                    val panelW = maxWidth
                    val panelH = maxHeight
                    Image(
                        painter = painterResource(id = R.drawable.hud_sabotage_panel_bg),
                        contentDescription = "Contador de sabotajes",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )

                    val counterText = if (sabotagesSurvived <= 3) "$sabotagesSurvived / 3" else "$sabotagesSurvived"
                    val fontSizeSp = (if (isCompact) 17f else 23f).sp

                    // Dynamic counter positioned inside the red glossy pill (center x=0.688, y=0.715)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset(
                                x = panelW * 0.485f,
                                y = panelH * 0.575f
                            )
                            .size(width = panelW * 0.406f, height = panelH * 0.285f)
                    ) {
                        OutlinedCartoonText(
                            text = counterText,
                            fontSize = fontSizeSp,
                            fillColor = Color.White,
                            strokeColor = Color(0xFF4A1803),
                            strokeWidthPx = if (isCompact) 4.5f else 6.5f
                        )
                    }
                }

                // 2. Center: Golden Stopwatch Timer (691x401 aspect 1.723)
                BoxWithConstraints(
                    modifier = Modifier
                        .height((92f * widgetScale).dp)
                        .aspectRatio(691f / 401f)
                        .testTag("sabotage_hud_timer")
                ) {
                    val watchW = maxWidth
                    val watchH = maxHeight
                    Image(
                        painter = painterResource(id = R.drawable.hud_timer_watch),
                        contentDescription = "Cronómetro de partida",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset(
                                x = watchW * 0.23f,
                                y = watchH * 0.398f
                            )
                            .size(width = watchW * 0.54f, height = watchH * 0.34f)
                    ) {
                        Text(
                            text = SabotageScoring.formatDuration(elapsedSec * 1000L),
                            maxLines = 1,
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = (if (isCompact) 21f else 28f).sp,
                                color = Color(0xFF4A2005),
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }

                // 3. Right: Vidas Panel with live Red & Grey Hearts (642x326 aspect 1.969)
                BoxWithConstraints(
                    modifier = Modifier
                        .height((76f * widgetScale).dp)
                        .aspectRatio(642f / 326f)
                        .testTag("sabotage_hud_lives")
                ) {
                    val vW = maxWidth
                    val vH = maxHeight
                    Image(
                        painter = painterResource(id = R.drawable.hud_vidas_panel_bg),
                        contentDescription = "Vidas restantes",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )

                    val displaySlots = maxLives.coerceIn(3, 4)
                    val filledHearts = lives.coerceIn(0, displaySlots)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(if (displaySlots == 4) 2.dp else 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .offset(
                                x = vW * 0.398f,
                                y = vH * 0.495f
                            )
                            .size(width = vW * 0.525f, height = vH * 0.35f)
                    ) {
                        for (i in 0 until displaySlots) {
                            val isAlive = i < filledHearts
                            Image(
                                painter = painterResource(
                                    id = if (isAlive) R.drawable.hud_heart_red else R.drawable.hud_heart_grey
                                ),
                                contentDescription = if (isAlive) "Vida activa" else "Vida perdida",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
            }

            // Active Sabotage Banner OR Warning Pill directly under stopwatch
            if (activeSabotage != null) {
                ActiveSabotageBanner(activeSabotage = activeSabotage)
            } else if (hasHumanSaboteur) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xD91A1026))
                        .border(1.5.dp, Color(0xFFF59E0B), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .testTag("sabotage_human_saboteur_pill")
                ) {
                    Text(
                        text = if (saboteurAmmoRemaining > 0) {
                            "😈 MANDO SABOTEADOR · $saboteurAmmoRemaining/${SabotageType.MAX_PLAYER_SABOTAGES} DISPONIBLES"
                        } else {
                            "😈 MANDO SABOTEADOR · 0/${SabotageType.MAX_PLAYER_SABOTAGES} RESTANTES"
                        },
                        style = TextStyle(
                            fontFamily = PressStart2PFontFamily,
                            fontSize = 8.sp,
                            color = Color(0xFFFDE68A)
                        )
                    )
                }
            } else if (nextWarningSeconds != null && nextWarningSeconds > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xE67F1D1D))
                        .border(1.5.dp, Color(0xFFFCA5A5), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .testTag("sabotage_warning_pill")
                ) {
                    Text(
                        text = "⚠️ ¡SABOTAJE EN ${nextWarningSeconds}s!",
                        style = TextStyle(
                            fontFamily = PressStart2PFontFamily,
                            fontSize = 9.sp,
                            color = Color(0xFFFEF08A)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveSabotageBanner(activeSabotage: ActiveSabotageEvent) {
    var remainingMs by remember(activeSabotage.id) {
        mutableLongStateOf(activeSabotage.durationMs)
    }

    LaunchedEffect(activeSabotage.id) {
        while (true) {
            val left = (activeSabotage.durationMs - (System.currentTimeMillis() - activeSabotage.startedAtMs)).coerceAtLeast(0L)
            remainingMs = left
            if (left <= 0L) break
            delay(100)
        }
    }

    val pct = (remainingMs.toFloat() / activeSabotage.durationMs.toFloat()).coerceIn(0f, 1f)
    val secText = String.format("%.1fs", remainingMs / 1000f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 250.dp, max = 380.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE60B0F1A))
            .border(2.dp, activeSabotage.type.badgeColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag("sabotage_active_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = activeSabotage.type.emoji, fontSize = 18.sp)
            Text(
                text = activeSabotage.type.title,
                style = TextStyle(
                    fontFamily = PressStart2PFontFamily,
                    fontSize = 10.sp,
                    color = Color.White
                )
            )
            Text(
                text = secText,
                style = TextStyle(
                    fontFamily = NunitoFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = activeSabotage.type.badgeColor
                )
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color(0x33FFFFFF))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(pct)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(activeSabotage.type.badgeColor)
            )
        }
    }
}

@Composable
private fun OutlinedCartoonText(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fillColor: Color,
    strokeColor: Color,
    strokeWidthPx: Float
) {
    Box(contentAlignment = Alignment.Center) {
        Text(
            text = text,
            maxLines = 1,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = fontSize,
                color = strokeColor,
                drawStyle = Stroke(
                    width = strokeWidthPx,
                    join = StrokeJoin.Round
                )
            )
        )
        Text(
            text = text,
            maxLines = 1,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = fontSize,
                color = fillColor
            )
        )
    }
}

@Composable
private fun SabotageResultOverlay(
    result: SabotageFinalResult,
    onRetry: () -> Unit,
    onExit: () -> Unit
) {
    val retryFocusRequester = remember { FocusRequester() }
    val backFocusRequester = remember { FocusRequester() }
    var retryFocused by remember { mutableStateOf(false) }
    var backFocused by remember { mutableStateOf(false) }

    LaunchedEffect(result) {
        delay(120)
        runCatching { retryFocusRequester.requestFocus() }
    }

    val rankColor = when (result.rank) {
        "S+" -> Color(0xFFFACC15)
        "S" -> Color(0xFFFB923C)
        "A" -> Color(0xFF4ADE80)
        "B" -> Color(0xFF38BDF8)
        else -> Color(0xFFF87171)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE005070E))
            .padding(24.dp)
            .testTag("sabotage_result_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF171E31), Color(0xFF0B101B))
                    )
                )
                .border(2.dp, rankColor.copy(alpha = 0.7f), RoundedCornerShape(28.dp))
                .padding(horizontal = 28.dp, vertical = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (result.isVictory) Color(0x3322C55E) else Color(0x33EF4444)
                        )
                        .border(
                            1.dp,
                            if (result.isVictory) Color(0xFF4ADE80) else Color(0xFFF87171),
                            CircleShape
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (result.isVictory) "🏁 ¡NIVEL COMPLETADO!" else "💀 GAME OVER · CAOS TOTAL",
                        style = TextStyle(
                            fontFamily = PressStart2PFontFamily,
                            fontSize = 10.sp,
                            color = if (result.isVictory) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                        )
                    )
                }

                if (result.isNewRecord) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x33FACC15))
                            .border(1.dp, Color(0xFFFACC15), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "🏆 ¡NUEVO RÉCORD!",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                color = Color(0xFFFDE047)
                            )
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0x80070B14))
                    .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(20.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(rankColor.copy(alpha = 0.35f), Color(0xFF0E1422))
                            )
                        )
                        .border(3.dp, rankColor, CircleShape)
                ) {
                    Text(
                        text = result.rank,
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 40.sp,
                            color = rankColor
                        )
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = result.rankTitle,
                        style = TextStyle(
                            fontFamily = PressStart2PFontFamily,
                            fontSize = 12.sp,
                            color = rankColor
                        )
                    )
                    Text(
                        text = "${result.totalScore} PTS INSERT COINS",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 30.sp,
                            color = Color.White
                        )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = "Mejor marca",
                            tint = Color(0xFFFACC15),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tu mejor marca: ${result.bestRecord} pts",
                            style = TextStyle(
                                fontFamily = NunitoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color(0xFFCBD5E1)
                            )
                        )
                    }
                }
            }

            Text(
                text = result.verdict,
                style = TextStyle(
                    fontFamily = NunitoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = Color(0xFFE2E8F0),
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ResultMetricTile(
                    label = "Tiempo",
                    value = SabotageScoring.formatDuration(result.elapsedMs),
                    accent = Color(0xFF38BDF8),
                    modifier = Modifier.weight(1f)
                )
                ResultMetricTile(
                    label = "Sabotajes",
                    value = "${result.sabotagesSurvived}",
                    accent = Color(0xFFFB7185),
                    modifier = Modifier.weight(1f)
                )
                ResultMetricTile(
                    label = "Vidas perdidas",
                    value = "${result.livesLost}",
                    accent = Color(0xFFFACC15),
                    modifier = Modifier.weight(1f)
                )
                ResultMetricTile(
                    label = "Pts cartucho",
                    value = "+${result.gameScoreGained}",
                    accent = Color(0xFF4ADE80),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF22C55E))
                        .then(
                            if (retryFocused) Modifier.border(3.dp, Color.White, RoundedCornerShape(16.dp))
                            else Modifier.border(1.5.dp, Color(0xFF86EFAC), RoundedCornerShape(16.dp))
                        )
                        .focusRequester(retryFocusRequester)
                        .focusProperties { right = backFocusRequester }
                        .onFocusChanged { retryFocused = it.isFocused }
                        .focusable()
                        .clickable { onRetry() }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .testTag("btn_sabotage_retry")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reintentar reto",
                            tint = Color(0xFF052E16),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "REINTENTAR RETO",
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 10.sp,
                                color = Color(0xFF052E16)
                            )
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B))
                        .then(
                            if (backFocused) Modifier.border(3.dp, Color.White, RoundedCornerShape(16.dp))
                            else Modifier.border(1.5.dp, Color(0xFF64748B), RoundedCornerShape(16.dp))
                        )
                        .focusRequester(backFocusRequester)
                        .focusProperties { left = retryFocusRequester }
                        .onFocusChanged { backFocused = it.isFocused }
                        .focusable()
                        .clickable { onExit() }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .testTag("btn_sabotage_back")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver a Retos",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "VOLVER A RETOS",
                            style = TextStyle(
                                fontFamily = PressStart2PFontFamily,
                                fontSize = 10.sp,
                                color = Color.White
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x660F172A))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp)
    ) {
        Text(
            text = value,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                color = accent
            )
        )
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = NunitoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color(0xFF94A3B8)
            )
        )
    }
}
