package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.PressStart2PFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class CameraPrankEvent(
    val id: Long,
    val targetSlot: Int,
    val prankId: String,
    val startedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class CameraPrankItem(
    val id: String,
    val emoji: String,
    val title: String,
    val subtitle: String
)

object CameraPrankCatalog {
    const val PRANK_DURATION_MS = 3200L

    val items = listOf(
        CameraPrankItem("water_bucket", "🪣", "Cubo de agua", "¡Splash!"),
        CameraPrankItem("mock_face", "😜", "Cara burlona", "¡Jajaja!"),
        CameraPrankItem("tomato", "🍅", "Tomatazo", "¡Splat!"),
        CameraPrankItem("pie", "🥧", "Tartazo", "¡Zasca!"),
        CameraPrankItem("ko_stars", "💫", "Estrellitas", "¡Mareo!"),
        CameraPrankItem("freeze", "🧊", "Congelar", "¡Brrr!"),
        CameraPrankItem("heart_kiss", "😘", "Besos", "¡Muak!"),
        CameraPrankItem("confetti", "🎉", "Fiesta", "¡Troleo!")
    )

    fun comicBadgeFor(prankId: String): Pair<String, Color> {
        return when (prankId) {
            "water_bucket" -> "¡SPLASH!" to Color(0xFF0284C7)
            "mock_face" -> "¡JAJAJA!" to Color(0xFFF59E0B)
            "tomato" -> "¡SPLAT!" to Color(0xFFDC2626)
            "pie" -> "¡ZASCA!" to Color(0xFFEC4899)
            "ko_stars" -> "¡PLOF!" to Color(0xFFEAB308)
            "freeze" -> "¡BRRR!" to Color(0xFF06B6D4)
            "heart_kiss" -> "¡MUAK!" to Color(0xFFE11D48)
            "confetti" -> "¡FIESTA!" to Color(0xFF8B5CF6)
            else -> "¡TOMA!" to Color(0xFFEF4444)
        }
    }
}

@Composable
fun CameraPrankAvatarEffect(
    prank: CameraPrankEvent,
    bubbleSizeDp: Int,
    modifier: Modifier = Modifier
) {
    var progress by remember(prank.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(prank.id) {
        val startNs = withFrameNanos { it }
        val totalNs = CameraPrankCatalog.PRANK_DURATION_MS * 1_000_000f
        while (true) {
            val nowNs = withFrameNanos { it }
            val t = ((nowNs - startNs) / totalNs).coerceIn(0f, 1f)
            progress = t
            if (t >= 1f) break
        }
    }

    val fadeOutAlpha = if (progress > 0.82f) ((1f - progress) / 0.18f).coerceIn(0f, 1f) else 1f
    val popScale = when {
        progress < 0.14f -> 0.4f + (progress / 0.14f) * 0.72f
        progress < 0.24f -> 1.12f - ((progress - 0.14f) / 0.10f) * 0.12f
        else -> 1f
    }
    val (badgeText, badgeColor) = remember(prank.prankId) {
        CameraPrankCatalog.comicBadgeFor(prank.prankId)
    }

    val shakeX = when (prank.prankId) {
        "water_bucket", "tomato", "pie" -> if (progress in 0.18f..0.46f) sin(progress * 90f) * 5f else 0f
        "ko_stars", "freeze" -> sin(progress * 42f) * 3f
        else -> 0f
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size((bubbleSizeDp + 24).dp)
            .graphicsLayer {
                alpha = fadeOutAlpha
                translationX = shakeX
            }
    ) {
        // Clipped layer inside the circular camera frame
        Box(
            modifier = Modifier
                .size(bubbleSizeDp.dp)
                .clip(CircleShape)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f

                when (prank.prankId) {
                    "water_bucket" -> {
                        // Water wash creeping from top to bottom
                        val fillLevel = ((progress - 0.18f) / 0.45f).coerceIn(0f, 1f)
                        if (fillLevel > 0f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x9938BDF8),
                                        Color(0xCC0284C7)
                                    )
                                ),
                                topLeft = Offset(0f, h * (1f - fillLevel * 0.85f)),
                                size = Size(w, h)
                            )
                        }
                        // Falling water streams & droplets
                        val streamAlpha = if (progress in 0.12f..0.72f) 0.9f else 0.35f
                        for (i in 0 until 7) {
                            val xPos = w * (0.2f + i * 0.1f)
                            val dropY = ((progress * 2.6f + i * 0.17f) % 1f) * h
                            drawLine(
                                color = Color(0xFFE0F2FE).copy(alpha = streamAlpha),
                                start = Offset(xPos, (dropY - h * 0.18f).coerceAtLeast(0f)),
                                end = Offset(xPos, dropY),
                                strokeWidth = w * 0.032f,
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = streamAlpha * 0.85f),
                                radius = w * 0.03f,
                                center = Offset(xPos + sin(i * 3f) * 4f, (dropY + h * 0.08f) % h)
                            )
                        }
                    }

                    "tomato" -> {
                        val splatScale = ((progress - 0.1f) / 0.16f).coerceIn(0.1f, 1f)
                        val drip = ((progress - 0.25f) / 0.75f).coerceIn(0f, 1f)
                        val r = w * 0.36f * splatScale
                        // Central tomato splat + lobes
                        for (i in 0 until 8) {
                            val ang = (i * (2.0 * PI / 8.0)).toFloat()
                            val dist = r * (0.55f + (i % 2) * 0.3f)
                            drawCircle(
                                color = Color(0xFFDC2626).copy(alpha = 0.88f),
                                radius = r * 0.44f,
                                center = Offset(cx + cos(ang) * dist, cy + sin(ang) * dist)
                            )
                        }
                        drawCircle(
                            color = Color(0xFFEF4444).copy(alpha = 0.92f),
                            radius = r * 0.78f,
                            center = Offset(cx, cy)
                        )
                        // Dripping red trails
                        for (i in -2..2) {
                            val dx = cx + i * w * 0.11f
                            val dy = cy + r * 0.4f + drip * h * 0.34f
                            drawLine(
                                color = Color(0xFFB91C1C).copy(alpha = 0.9f),
                                start = Offset(dx, cy),
                                end = Offset(dx, dy),
                                strokeWidth = w * 0.045f,
                                cap = StrokeCap.Round
                            )
                        }
                        // Yellow seeds
                        for (i in 0 until 6) {
                            val ang = i * 1.05f
                            drawCircle(
                                color = Color(0xFFFDE047),
                                radius = w * 0.024f,
                                center = Offset(cx + cos(ang) * r * 0.42f, cy + sin(ang) * r * 0.42f)
                            )
                        }
                    }

                    "pie" -> {
                        val splat = ((progress - 0.08f) / 0.16f).coerceIn(0.1f, 1f)
                        val drip = ((progress - 0.22f) / 0.78f).coerceIn(0f, 1f)
                        val r = w * 0.4f * splat
                        // Fluffy white cream puffs
                        for (i in 0 until 9) {
                            val ang = (i * (2.0 * PI / 9.0)).toFloat()
                            drawCircle(
                                color = Color(0xFFFFFBEB).copy(alpha = 0.95f),
                                radius = r * 0.42f,
                                center = Offset(cx + cos(ang) * r * 0.52f, cy + sin(ang) * r * 0.52f)
                            )
                        }
                        drawCircle(
                            color = Color.White.copy(alpha = 0.96f),
                            radius = r * 0.7f,
                            center = Offset(cx, cy)
                        )
                        // Cream drips
                        for (i in -2..2) {
                            val dx = cx + i * w * 0.12f
                            drawLine(
                                color = Color(0xFFFEF3C7),
                                start = Offset(dx, cy + r * 0.2f),
                                end = Offset(dx, cy + r * 0.45f + drip * h * 0.35f),
                                strokeWidth = w * 0.055f,
                                cap = StrokeCap.Round
                            )
                        }
                        // Red cherry on top sliding slightly
                        drawCircle(
                            color = Color(0xFFE11D48),
                            radius = w * 0.075f * splat,
                            center = Offset(cx + w * 0.03f, cy + drip * h * 0.12f)
                        )
                    }

                    "freeze" -> {
                        val frost = (progress / 0.25f).coerceIn(0f, 1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0x22E0F2FE),
                                    Color(0xAA38BDF8).copy(alpha = 0.75f * frost)
                                )
                            ),
                            radius = w * 0.5f,
                            center = Offset(cx, cy)
                        )
                        // Ice crystal spokes from border
                        for (i in 0 until 8) {
                            val ang = (i * PI / 4.0).toFloat()
                            val inner = w * (0.5f - 0.24f * frost)
                            val outer = w * 0.5f
                            drawLine(
                                color = Color.White.copy(alpha = 0.85f * frost),
                                start = Offset(cx + cos(ang) * outer, cy + sin(ang) * outer),
                                end = Offset(cx + cos(ang) * inner, cy + sin(ang) * inner),
                                strokeWidth = w * 0.03f,
                                cap = StrokeCap.Round
                            )
                        }
                        // Falling snowflakes
                        for (i in 0 until 10) {
                            val sx = w * ((i * 0.19f + 0.08f) % 0.92f)
                            val sy = ((progress * 1.9f + i * 0.23f) % 1f) * h
                            drawCircle(
                                color = Color.White.copy(alpha = 0.9f),
                                radius = w * 0.025f,
                                center = Offset(sx, sy)
                            )
                        }
                    }

                    "mock_face" -> {
                        val wobble = sin(progress * 28f) * 14f
                        rotate(wobble, pivot = Offset(cx, cy)) {
                            // Cartoon yellow teasing face peeking over the avatar
                            val r = w * 0.33f * popScale
                            drawCircle(
                                color = Color(0xFFFACC15),
                                radius = r,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color(0xFF713F12),
                                radius = r,
                                center = Offset(cx, cy),
                                style = Stroke(width = w * 0.03f)
                            )
                            // Winking left eye & wide right eye
                            drawLine(
                                color = Color(0xFF1E293B),
                                start = Offset(cx - r * 0.45f, cy - r * 0.18f),
                                end = Offset(cx - r * 0.15f, cy - r * 0.1f),
                                strokeWidth = w * 0.045f,
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = Color.White,
                                radius = r * 0.2f,
                                center = Offset(cx + r * 0.32f, cy - r * 0.16f)
                            )
                            drawCircle(
                                color = Color(0xFF0F172A),
                                radius = r * 0.1f,
                                center = Offset(cx + r * 0.32f, cy - r * 0.16f)
                            )
                            // Smile + cheeky pink tongue sticking out
                            drawArc(
                                color = Color(0xFF1E293B),
                                startAngle = 15f,
                                sweepAngle = 150f,
                                useCenter = false,
                                topLeft = Offset(cx - r * 0.45f, cy - r * 0.05f),
                                size = Size(r * 0.9f, r * 0.65f),
                                style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
                            )
                            drawRoundRect(
                                color = Color(0xFFFB7185),
                                topLeft = Offset(cx - r * 0.18f, cy + r * 0.34f),
                                size = Size(r * 0.4f, r * 0.45f),
                                cornerRadius = CornerRadius(r * 0.2f, r * 0.2f)
                            )
                        }
                    }

                    "heart_kiss" -> {
                        for (i in 0 until 8) {
                            val t = ((progress * 1.8f + i * 0.13f) % 1f)
                            val hx = w * (0.16f + (i % 4) * 0.22f) + sin(t * 8f + i) * w * 0.05f
                            val hy = h * (0.92f - t * 0.85f)
                            val hr = w * (0.07f + (i % 3) * 0.02f)
                            val c = if (i % 2 == 0) Color(0xFFF43F5E) else Color(0xFFEC4899)
                            drawCircle(c, hr * 0.6f, Offset(hx - hr * 0.42f, hy))
                            drawCircle(c, hr * 0.6f, Offset(hx + hr * 0.42f, hy))
                            val tri = Path().apply {
                                moveTo(hx - hr * 0.95f, hy + hr * 0.2f)
                                lineTo(hx + hr * 0.95f, hy + hr * 0.2f)
                                lineTo(hx, hy + hr * 1.25f)
                                close()
                            }
                            drawPath(tri, c)
                        }
                    }

                    "confetti" -> {
                        val colors = listOf(
                            Color(0xFFFACC15),
                            Color(0xFFEF4444),
                            Color(0xFF22D3EE),
                            Color(0xFF4ADE80),
                            Color(0xFFA855F7)
                        )
                        for (i in 0 until 18) {
                            val ang = i * 0.68f
                            val speed = 0.2f + (i % 5) * 0.12f
                            val px = cx + cos(ang) * w * speed * (progress * 1.6f).coerceAtMost(1.1f)
                            val py = cy + sin(ang) * h * speed * (progress * 1.3f) + progress * progress * h * 0.45f
                            rotate(progress * 360f + i * 35f, pivot = Offset(px, py)) {
                                drawRect(
                                    color = colors[i % colors.size],
                                    topLeft = Offset(px - w * 0.03f, py - h * 0.018f),
                                    size = Size(w * 0.06f, h * 0.036f)
                                )
                            }
                        }
                    }

                    "ko_stars" -> {
                        // Orbiting golden stars in upper ring
                        for (i in 0 until 5) {
                            val ang = progress * 10f + i * (2.0 * PI / 5.0).toFloat()
                            val sx = cx + cos(ang) * w * 0.34f
                            val sy = h * 0.24f + sin(ang) * h * 0.1f
                            val sr = w * 0.08f
                            val star = Path().apply {
                                for (k in 0 until 10) {
                                    val rad = if (k % 2 == 0) sr else sr * 0.42f
                                    val a = (k * PI / 5.0 - PI / 2.0).toFloat()
                                    val vx = sx + cos(a) * rad
                                    val vy = sy + sin(a) * rad
                                    if (k == 0) moveTo(vx, vy) else lineTo(vx, vy)
                                }
                                close()
                            }
                            drawPath(star, Color(0xFFFACC15))
                        }
                    }
                }
            }
        }

        // Extra outside-the-circle water bucket pouring from top-right
        if (prank.prankId == "water_bucket") {
            val tilt = when {
                progress < 0.16f -> -15f - (progress / 0.16f) * 105f
                progress < 0.72f -> -120f + sin(progress * 20f) * 6f
                else -> -120f + ((progress - 0.72f) / 0.28f) * 60f
            }
            Text(
                text = "🪣",
                fontSize = (bubbleSizeDp * 0.34f).sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset {
                        IntOffset(
                            x = (-6).dp.roundToPx(),
                            y = (-4).dp.roundToPx()
                        )
                    }
                    .graphicsLayer {
                        rotationZ = tilt
                        scaleX = popScale
                        scaleY = popScale
                    }
            )
        } else if (prank.prankId == "heart_kiss") {
            Text(
                text = "💋",
                fontSize = (bubbleSizeDp * 0.28f).sp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { IntOffset((-12).dp.roundToPx(), 0) }
                    .graphicsLayer {
                        scaleX = popScale
                        scaleY = popScale
                    }
            )
        }

        // Comic punch badge at top of the videocall avatar
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-6).dp)
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                    rotationZ = -4f
                }
                .clip(RoundedCornerShape(10.dp))
                .background(badgeColor)
                .border(1.5.dp, Color.White, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = badgeText,
                style = TextStyle(
                    fontFamily = PressStart2PFontFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            )
        }
    }
}
