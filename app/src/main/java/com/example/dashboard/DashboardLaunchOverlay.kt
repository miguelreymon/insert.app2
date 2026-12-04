package com.example.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.InputModeController
import com.example.data.RomManager
import com.example.model.GameInfo
import com.example.ui.theme.DosisFontFamily
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class LaunchRequest(
    val title: String,
    val emulatorName: String,
    val consoleKey: String,
    val iconAsset: String?,
    val c1: Color,
    val c2: Color,
    val coverSource: String?,
    val sourceRectPx: Rect?,
    val supabaseGame: GameInfo?,
    val isSpeedrun: Boolean = false,
    val isSabotageMode: Boolean = false
)

private data class SparkSpec(
    val dx: Float,
    val dy: Float,
    val durationMs: Int,
    val delayMs: Int,
    val scale: Float
)

@Composable
fun DashboardLaunchOverlay(
    request: LaunchRequest,
    onLaunchReady: (GameInfo, Boolean) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var statusText by remember(request) { mutableStateOf("") }
    var downloadProgress by remember(request) { mutableFloatStateOf(0f) }
    var isDownloadFinished by remember(request) { mutableStateOf(false) }
    var errorMessage by remember(request) { mutableStateOf<String?>(null) }
    var retryToken by remember { mutableStateOf(0) }

    // Animation states replicating NPLaunch
    val overlayAlpha = remember { Animatable(0f) }
    val flyProgress = remember { Animatable(0f) }
    val infoAlpha = remember { Animatable(0f) }
    val barProgress = remember { Animatable(0f) }
    val zoomScale = remember { Animatable(1f) }
    val flashAlpha = remember { Animatable(0f) }
    val blackAlpha = remember { Animatable(0f) }
    val shineX = remember { Animatable(-1.3f) }
    val ring1 = remember { Animatable(0f) }
    val ring2 = remember { Animatable(0f) }
    val ring3 = remember { Animatable(0f) }

    val sparks = remember(request) {
        List(34) {
            val angle = Random.nextDouble(0.0, PI * 2.0)
            val dist = 240.0 + Random.nextDouble(0.0, 520.0)
            SparkSpec(
                dx = (cos(angle) * dist).toFloat(),
                dy = (sin(angle) * dist).toFloat(),
                durationMs = 900 + Random.nextInt(900),
                delayMs = Random.nextInt(250),
                scale = 0.5f + Random.nextFloat()
            )
        }
    }
    val sparkProgress = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "launch_loops")
    val floatY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cover_float_y"
    )
    val raysRot by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 80f,
        animationSpec = infiniteRepeatable(
            animation = tween(5000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rays_rot"
    )

    val retryFocusRequester = remember { FocusRequester() }
    val backFocusRequester = remember { FocusRequester() }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            delay(80)
            val target = if (request.supabaseGame != null) retryFocusRequester else backFocusRequester
            runCatching { target.requestFocus() }
        }
    }

    DisposableEffect(errorMessage) {
        val restorer = {
            if (errorMessage != null) {
                val target = if (request.supabaseGame != null) retryFocusRequester else backFocusRequester
                runCatching { target.requestFocus() }.isSuccess
            } else {
                false
            }
        }
        InputModeController.currentFocusRestorer = restorer
        onDispose {
            if (InputModeController.currentFocusRestorer === restorer) {
                InputModeController.currentFocusRestorer = null
            }
        }
    }

    BackHandler {
        onCancel()
    }

    LaunchedEffect(request, retryToken) {
        errorMessage = null
        isDownloadFinished = false
        downloadProgress = 0f
        overlayAlpha.snapTo(0f)
        flyProgress.snapTo(0f)
        infoAlpha.snapTo(0f)
        barProgress.snapTo(0f)
        zoomScale.snapTo(1f)
        flashAlpha.snapTo(0f)
        blackAlpha.snapTo(0f)
        shineX.snapTo(-1.3f)
        ring1.snapTo(0f)
        ring2.snapTo(0f)
        ring3.snapTo(0f)
        sparkProgress.snapTo(0f)

        val targetGame = request.supabaseGame
        if (targetGame == null) {
            // Still play the entrance so user sees the feedback cleanly, then show unavailable message
            launch { overlayAlpha.animateTo(1f, tween(320)) }
            launch { flyProgress.animateTo(1f, tween(750, easing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f))) }
            delay(500)
            infoAlpha.animateTo(1f, tween(400))
            statusText = "Este título aún no está disponible en Supabase"
            errorMessage = "\"${request.title}\" es un destacado de catálogo y todavía no tiene ROM en Supabase."
            return@LaunchedEffect
        }

        coroutineScope {
            val downloadJob = async {
                if (RomManager.isRomDownloaded(context, targetGame)) {
                    downloadProgress = 100f
                    isDownloadFinished = true
                    Result.success(RomManager.getRomFile(context, targetGame))
                } else {
                    RomManager.downloadRom(context, targetGame) { p ->
                        downloadProgress = p
                    }.also { res ->
                        if (res.isSuccess) {
                            downloadProgress = 100f
                            isDownloadFinished = true
                        }
                    }
                }
            }

            // 1. Fade in backdrop + fly cover from card rect to center
            launch { overlayAlpha.animateTo(1f, tween(380)) }
            launch {
                flyProgress.animateTo(
                    1f,
                    tween(820, easing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f))
                )
            }
            launch {
                delay(480)
                ring1.animateTo(1f, tween(1350, easing = CubicBezierEasing(0.15f, 0.7f, 0.3f, 1f)))
            }
            launch {
                delay(740)
                ring2.animateTo(1f, tween(1350, easing = CubicBezierEasing(0.15f, 0.7f, 0.3f, 1f)))
            }
            launch {
                delay(480)
                sparkProgress.animateTo(1f, tween(1600, easing = LinearEasing))
            }
            launch {
                delay(820)
                infoAlpha.animateTo(1f, tween(450))
            }
            launch {
                delay(900)
                shineX.animateTo(1.3f, tween(1000, easing = FastOutSlowInEasing))
            }

            // Status messages + progress bar synced with real download
            delay(850)
            statusText = "Iniciando ${request.emulatorName}…"
            barProgress.animateTo(0.38f, tween(650, easing = LinearEasing))

            statusText = if (isDownloadFinished) "Cargando juego…" else "Descargando ROM (${downloadProgress.toInt()}%)…"
            barProgress.animateTo(0.72f, tween(650, easing = LinearEasing))

            statusText = if (isDownloadFinished) "Sincronizando mando…" else "Descargando ROM (${downloadProgress.toInt()}%)…"
            barProgress.animateTo(0.91f, tween(600, easing = LinearEasing))

            while (!downloadJob.isCompleted) {
                statusText = "Descargando ROM (${downloadProgress.toInt()}%)…"
                barProgress.snapTo((0.2f + (downloadProgress / 100f) * 0.76f).coerceIn(0.2f, 0.96f))
                delay(120)
            }

            val result = downloadJob.await()
            if (result.isFailure) {
                errorMessage = result.exceptionOrNull()?.message ?: "Error al preparar el juego"
                statusText = "Error de carga"
                return@coroutineScope
            }

            // Final sequence: ¡Todo listo! -> Zoom -> Flash -> Black -> Launch Emulator!
            statusText = "¡Todo listo!"
            barProgress.animateTo(1f, tween(220))
            delay(180)

            launch { infoAlpha.animateTo(0f, tween(240)) }
            launch { ring3.animateTo(1f, tween(700)) }
            zoomScale.animateTo(0.93f, tween(130))
            launch { flashAlpha.animateTo(1f, tween(240)) }
            zoomScale.animateTo(6.5f, tween(520, easing = CubicBezierEasing(0.6f, 0f, 0.25f, 1f)))
            blackAlpha.animateTo(1f, tween(160))

            RecentGamesManager.recordPlayedGame(context, targetGame)
            onLaunchReady(targetGame, request.isSpeedrun)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .alpha(overlayAlpha.value)
    ) {
        val screenWPx = with(density) { maxWidth.toPx() }
        val screenHPx = with(density) { maxHeight.toPx() }
        val u = min(maxWidth.value / 1920f, maxHeight.value / 1080f)
        val s = remember(u) { StageScale(u) }

        val targetSizePx = min(screenHPx * 0.44f, with(density) { s.dp(480f).toPx() })
        val centerY = screenHPx * 0.42f
        val targetX = screenWPx / 2f - targetSizePx / 2f
        val targetY = centerY - targetSizePx / 2f

        val startRect = request.sourceRectPx ?: Rect(
            left = targetX,
            top = targetY + 120f,
            right = targetX + targetSizePx * 0.6f,
            bottom = targetY + 120f + targetSizePx * 0.6f
        )

        val p = flyProgress.value
        val curLeft = startRect.left + (targetX - startRect.left) * p
        val curTop = startRect.top + (targetY - startRect.top) * p
        val curW = startRect.width + (targetSizePx - startRect.width) * p
        val curH = startRect.height + (targetSizePx - startRect.height) * p
        val flyTilt = if (p < 0.7f) (-2.5f * (p / 0.7f)) else (-2.5f * (1f - (p - 0.7f) / 0.3f))
        val flyScale = if (p < 0.7f) (1f + 0.09f * (p / 0.7f)) else (1.09f - 0.09f * ((p - 0.7f) / 0.3f))

        // 1. Deep radial aura backdrop (.lc-bg)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF507080E))
                .background(
                    Brush.radialGradient(
                        colors = listOf(request.c1.copy(alpha = 0.34f), Color.Transparent),
                        center = Offset(screenWPx * 0.5f, centerY),
                        radius = screenWPx * 0.62f
                    )
                )
        )

        // 2. Rotating rays + expanding rings + sparks
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, centerY)
            // Conic rays
            rotate(degrees = raysRot, pivot = center) {
                val rayRadius = min(size.width, size.height) * 0.85f
                val count = 22
                val sweep = 360f / count
                for (i in 0 until count) {
                    drawArc(
                        brush = Brush.radialGradient(
                            colors = listOf(request.c1.copy(alpha = 0.28f), Color.Transparent),
                            center = center,
                            radius = rayRadius
                        ),
                        startAngle = i * sweep,
                        sweepAngle = sweep * 0.34f,
                        useCenter = true,
                        topLeft = Offset(center.x - rayRadius, center.y - rayRadius),
                        size = Size(rayRadius * 2f, rayRadius * 2f)
                    )
                }
            }

            // Rings
            listOf(ring1.value to request.c1, ring2.value to request.c1, ring3.value to Color.White).forEach { (prog, col) ->
                if (prog in 0.01f..0.99f) {
                    val r = (targetSizePx * 0.35f) * (0.6f + prog * 4f)
                    drawCircle(
                        color = col.copy(alpha = (1f - prog) * 0.9f),
                        radius = r,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f * density.density)
                    )
                }
            }

            // Sparks
            val sp = sparkProgress.value
            if (sp in 0.01f..0.99f) {
                sparks.forEach { spk ->
                    val localT = ((sp * 1600f - spk.delayMs) / spk.durationMs).coerceIn(0f, 1f)
                    if (localT in 0.01f..0.99f) {
                        val pos = Offset(
                            center.x + spk.dx * u * localT,
                            center.y + spk.dy * u * localT
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 1f - localT),
                            radius = 6f * spk.scale * (1f - localT * 0.7f) * density.density,
                            center = pos
                        )
                    }
                }
            }
        }

        // 3. Flying / Floating / Zooming Cover (.lc-cover)
        val extraFloat = if (p >= 0.99f && errorMessage == null && zoomScale.value == 1f) floatY else 0f
        val coverSizeDp = with(density) { curW.toDp() }
        val coverHeightDp = with(density) { curH.toDp() }

        Box(
            modifier = Modifier
                .offset { IntOffset(curLeft.roundToInt(), (curTop + extraFloat).roundToInt()) }
                .size(width = coverSizeDp, height = coverHeightDp)
                .graphicsLayer {
                    scaleX = flyScale * zoomScale.value
                    scaleY = flyScale * zoomScale.value
                    rotationZ = flyTilt
                }
                .clip(RoundedCornerShape(s.dp(if (p > 0.5f) 30f else 16f)))
                .background(Brush.linearGradient(listOf(request.c1, request.c2)))
                .border(s.dp(5f), Color.White, RoundedCornerShape(s.dp(if (p > 0.5f) 30f else 16f)))
        ) {
            if (!request.coverSource.isNullOrBlank()) {
                DashboardImage(
                    source = request.coverSource,
                    contentDescription = request.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(s.dp(24f))) {
                    Text(
                        text = request.title,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(38f),
                            color = Color.White
                        )
                    )
                }
            }

            // Glossy shine sweep
            if (shineX.value in -1.25f..1.25f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = shineX.value * curW }
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = 0.55f),
                                1f to Color.Transparent
                            )
                        )
                )
            }
        }

        // 4. Info & Progress Bar (.lc-info)
        val infoTopDp = with(density) { (targetY + targetSizePx).toDp() } + s.dp(46f)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(s.dp(12f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = infoTopDp, start = s.dp(60f), end = s.dp(60f))
                .alpha(infoAlpha.value)
        ) {
            // Emulator pill (.lc-emu)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(s.dp(12f)),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(s.dp(2f), Color.White.copy(alpha = 0.22f), CircleShape)
                    .padding(start = s.dp(8f), end = s.dp(26f), top = s.dp(6f), bottom = s.dp(6f))
            ) {
                if (!request.iconAsset.isNullOrBlank()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(s.dp(50f))
                            .clip(RoundedCornerShape(s.dp(14f)))
                            .background(Color(0xFF12121A))
                            .border(s.dp(2f), request.c1, RoundedCornerShape(s.dp(14f)))
                    ) {
                        DashboardImage(
                            source = request.iconAsset,
                            modifier = Modifier.size(s.dp(36f)),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
                Text(
                    text = request.emulatorName.uppercase(),
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(25f),
                        letterSpacing = s.sp(2.5f),
                        color = Color.White
                    )
                )
            }

            val titleSp = when {
                request.title.length > 34 -> s.sp(44f)
                request.title.length > 22 -> s.sp(54f)
                else -> s.sp(64f)
            }
            Text(
                text = request.title,
                textAlign = TextAlign.Center,
                maxLines = 2,
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = titleSp,
                    color = Color.White,
                    shadow = Shadow(Color(0x99000000), Offset(0f, 4f), 24f)
                )
            )

            if (errorMessage == null) {
                Box(
                    modifier = Modifier
                        .width(s.dp(620f))
                        .height(s.dp(14f))
                        .clip(RoundedCornerShape(s.dp(14f)))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(barProgress.value.coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(s.dp(14f)))
                            .background(Brush.horizontalGradient(listOf(request.c1, request.c2)))
                    )
                }

                Text(
                    text = statusText.uppercase(),
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = s.sp(22f),
                        letterSpacing = s.sp(4f),
                        color = Color.White.copy(alpha = 0.8f)
                    )
                )
            } else {
                Text(
                    text = errorMessage ?: "",
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = s.sp(24f),
                        color = Color(0xFFFF8A80)
                    )
                )
                Spacer(modifier = Modifier.height(s.dp(8f)))
                CompositionLocalProvider(LocalDashboardFocusEnabled provides true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(s.dp(16f))) {
                        if (request.supabaseGame != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(request.c1, request.c2)))
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = backFocusRequester
                                    }
                                    .dashboardFocusable(
                                        accentColor = request.c1,
                                        cornerRadius = s.dp(32f),
                                        focusRequester = retryFocusRequester,
                                        onClick = { retryToken++ }
                                    )
                                    .padding(horizontal = s.dp(32f), vertical = s.dp(14f))
                            ) {
                                Text(
                                    text = "Reintentar",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(24f),
                                        color = Color.White
                                    )
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .border(s.dp(2f), Color.White.copy(alpha = 0.5f), CircleShape)
                                .focusProperties {
                                    up = FocusRequester.Cancel
                                    down = FocusRequester.Cancel
                                    left = if (request.supabaseGame != null) retryFocusRequester else FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                }
                                .dashboardFocusable(
                                    accentColor = request.c1,
                                    cornerRadius = s.dp(32f),
                                    focusRequester = backFocusRequester,
                                    onClick = { onCancel() }
                                )
                                .padding(horizontal = s.dp(32f), vertical = s.dp(14f))
                        ) {
                            Text(
                                text = "Volver",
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

        // 5. Flash + Black fade out
        if (flashAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(flashAlpha.value)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.White, request.c1.copy(alpha = 0.4f)),
                            center = Offset(screenWPx * 0.5f, centerY),
                            radius = screenWPx * 0.9f
                        )
                    )
            )
        }
        if (blackAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(blackAlpha.value)
                    .background(Color.Black)
            )
        }
    }
}
