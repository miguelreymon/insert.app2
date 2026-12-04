package com.example.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.InputModeController
import com.example.data.UserProfileManager
import com.example.ui.theme.DosisFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun DashboardIntroScreen(
    onIntroComplete: (DashboardUniverse) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var code by remember { mutableStateOf("") }
    var statusState by remember { mutableStateOf(0) } // 0=idle, 1=ok, -1=err
    var isUniverseStep by remember { mutableStateOf(false) }
    var isFadingOut by remember { mutableStateOf(false) }

    val shakeOffset = remember { Animatable(0f) }
    val keyFocusRequesters = remember { List(2) { List(5) { FocusRequester() } } }
    val firstKeyFocusRequester = keyFocusRequesters[0][0]
    var lastKeyFocusRequester by remember { mutableStateOf(firstKeyFocusRequester) }

    val uniFocusRequesters = remember { List(DASHBOARD_UNIVERSES.size) { FocusRequester() } }
    val firstUniverseFocusRequester = uniFocusRequesters[0]
    var lastUniverseFocusRequester by remember { mutableStateOf(firstUniverseFocusRequester) }

    val logoScale = remember { Animatable(0.7f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoOffsetY = remember { Animatable(-60f) }

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, tween(650))
        }
        launch {
            logoScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
        }
        launch {
            logoOffsetY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 260f))
        }
        delay(250)
        runCatching { firstKeyFocusRequester.requestFocus() }
    }

    LaunchedEffect(isUniverseStep) {
        delay(if (isUniverseStep) 350 else 200)
        val target = if (isUniverseStep) lastUniverseFocusRequester else lastKeyFocusRequester
        runCatching { target.requestFocus() }
    }

    DisposableEffect(isUniverseStep) {
        val restorer = {
            val target = if (isUniverseStep) lastUniverseFocusRequester else lastKeyFocusRequester
            runCatching { target.requestFocus() }.isSuccess
        }
        InputModeController.currentFocusRestorer = restorer
        onDispose {
            if (InputModeController.currentFocusRestorer === restorer) {
                InputModeController.currentFocusRestorer = null
            }
        }
    }

    BackHandler(enabled = isUniverseStep) {
        isUniverseStep = false
        code = ""
        statusState = 0
    }

    BackHandler(enabled = !isUniverseStep) {
        if (code.isNotEmpty() && statusState == 0) {
            code = code.dropLast(1)
        }
    }

    fun submitDigit(digit: Int) {
        if (statusState != 0 || isUniverseStep || code.length >= 5) return
        val next = code + digit.toString()
        code = next
        if (next.length == 5) {
            if (UserProfileManager.loginWithPin(context, next)) {
                statusState = 1
                scope.launch {
                    delay(650)
                    isUniverseStep = true
                }
            } else {
                statusState = -1
                scope.launch {
                    shakeOffset.animateTo(-12f, tween(70))
                    shakeOffset.animateTo(12f, tween(90))
                    shakeOffset.animateTo(-8f, tween(80))
                    shakeOffset.animateTo(0f, tween(70))
                    delay(600)
                    code = ""
                    statusState = 0
                }
            }
        }
    }

    val stageAlpha by animateFloatAsState(
        targetValue = if (isFadingOut) 0f else 1f,
        animationSpec = tween(550),
        label = "intro_out_alpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF05060A))
            .alpha(stageAlpha)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && !isUniverseStep && statusState == 0) {
                    val digit = when (keyEvent.key) {
                        Key.Zero, Key.NumPad0 -> 0
                        Key.One, Key.NumPad1 -> 1
                        Key.Two, Key.NumPad2 -> 2
                        Key.Three, Key.NumPad3 -> 3
                        Key.Four, Key.NumPad4 -> 4
                        Key.Five, Key.NumPad5 -> 5
                        Key.Six, Key.NumPad6 -> 6
                        Key.Seven, Key.NumPad7 -> 7
                        Key.Eight, Key.NumPad8 -> 8
                        Key.Nine, Key.NumPad9 -> 9
                        else -> null
                    }
                    if (digit != null) {
                        submitDigit(digit)
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.key == Key.Backspace && code.isNotEmpty()) {
                        code = code.dropLast(1)
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        val isPortrait = maxWidth <= maxHeight
        val u = if (isPortrait) {
            min(maxWidth.value / 760f, maxHeight.value / 1250f)
        } else {
            min(maxWidth.value / 1900f, maxHeight.value / 900f)
        }
        val s = remember(u) { StageScale(u) }

        // Layer 1: Original crisp animated background (bg_arcade_home)
        AnimatedAssetImage(
            assetRelativePath = "gifbg.webp",
            drawableRes = R.drawable.bg_arcade_home,
            modifier = Modifier.fillMaxSize()
        )

        // Layer 2: Shade overlay (.in-shade)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x1A0A061E), Color(0x99050410)),
                        radius = 1200f
                    )
                )
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x59000000),
                        0.3f to Color.Transparent,
                        0.7f to Color.Transparent,
                        1f to Color(0x73000000)
                    )
                )
        )

        // Layer 3: Universe backdrop (.in-uni)
        val uniOverlayAlpha by animateFloatAsState(
            targetValue = if (isUniverseStep) 1f else 0f,
            animationSpec = tween(750),
            label = "uni_bg_alpha"
        )
        if (uniOverlayAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(uniOverlayAlpha)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF3A4A1A), Color(0xFF1C2A12), Color(0xFF05080A)),
                            center = Offset(maxWidth.value * 0.6f, maxHeight.value * 0.6f),
                            radius = 1600f
                        )
                    )
            )
        }

        // Layer 4: Head Logo + Tagline (.in-head)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = s.dp(56f))
                .graphicsLayer {
                    alpha = logoAlpha.value
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    translationY = logoOffsetY.value
                }
        ) {
            DashboardImage(
                source = "img/logo.webp",
                contentDescription = "Insert Coins",
                modifier = Modifier
                    .width(s.dp(690f))
                    .height(s.dp(105f)),
                contentScale = ContentScale.Fit
            )
            Spacer(modifier = Modifier.height(s.dp(10f)))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append("TU  INFANCIA  ") }
                    withStyle(SpanStyle(color = Color(0xFF2A8CFF))) { append("R") }
                    withStyle(SpanStyle(color = Color(0xFF3FBF3F))) { append("E") }
                    withStyle(SpanStyle(color = Color(0xFFFFD02A))) { append("V") }
                    withStyle(SpanStyle(color = Color(0xFF2A8CFF))) { append("I") }
                    withStyle(SpanStyle(color = Color(0xFF3FBF3F))) { append("V") }
                    withStyle(SpanStyle(color = Color(0xFFFFD02A))) { append("E") }
                },
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = s.sp(54f),
                    letterSpacing = s.sp(-1f),
                    shadow = Shadow(
                        color = Color(0xFF2A2630),
                        offset = Offset(s.dp(4f).value, s.dp(4f).value),
                        blurRadius = 3f
                    )
                ),
                textAlign = TextAlign.Center
            )
        }

        // Layer 5A: PIN Keypad Gate (.in-gate)
        AnimatedVisibility(
            visible = !isUniverseStep,
            enter = fadeIn(tween(400)),
            exit = fadeOut(tween(450)) + slideOutVertically { -20 },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = s.dp(if (isPortrait) 230f else 258f))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                val borderColor = when (statusState) {
                    1 -> Color(0xFF7DFF8A)
                    -1 -> Color(0xFFFF4A3A)
                    else -> Color(0xFFFFC928)
                }
                val labelColor = when (statusState) {
                    1 -> Color(0xFF7DFF8A)
                    -1 -> Color(0xFFFF6A5A)
                    else -> Color.White
                }
                val labelText = when (statusState) {
                    1 -> "ACCESO CONCEDIDO"
                    -1 -> "CLAVE INCORRECTA"
                    else -> "INTRODUCE LA CLAVE DE ACCESO"
                }

                // .kp card
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(s.dp(14f)),
                    modifier = Modifier
                        .width(s.dp(560f))
                        .clip(RoundedCornerShape(s.dp(34f)))
                        .background(Color(0xD60E101C))
                        .border(s.dp(4f), borderColor, RoundedCornerShape(s.dp(34f)))
                        .padding(horizontal = s.dp(22f), vertical = s.dp(20f))
                        .testTag("intro_keypad_card")
                ) {
                    Text(
                        text = labelText,
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(18f),
                            letterSpacing = s.sp(4f),
                            color = labelColor
                        )
                    )

                    // 5 PIN digit slots (.kp-code)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(s.dp(12f)),
                        modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                    ) {
                        for (i in 0 until 5) {
                            val filled = i < code.length
                            val slotScale by animateFloatAsState(
                                targetValue = if (filled) 1.06f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                                label = "pin_slot_$i"
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = s.dp(70f), height = s.dp(80f))
                                    .graphicsLayer {
                                        scaleX = slotScale
                                        scaleY = slotScale
                                    }
                                    .clip(RoundedCornerShape(s.dp(16f)))
                                    .background(if (filled) Color(0xFFFFC928) else Color(0xFF262A3C))
                                    .border(
                                        s.dp(3f),
                                        if (filled) Color(0xFFFFF3B0) else Color(0xFF4A4C5C),
                                        RoundedCornerShape(s.dp(16f))
                                    )
                            ) {
                                if (filled) {
                                    Text(
                                        text = "•",
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(56f),
                                            color = Color(0xFF2A2008)
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // 10-button numeric grid (1..5 / 6..0)
                    val rows = listOf(listOf(1, 2, 3, 4, 5), listOf(6, 7, 8, 9, 0))
                    Column(verticalArrangement = Arrangement.spacedBy(s.dp(10f))) {
                        rows.forEachIndexed { rIdx, rowDigits ->
                            Row(horizontalArrangement = Arrangement.spacedBy(s.dp(10f))) {
                                rowDigits.forEachIndexed { cIdx, d ->
                                    val req = keyFocusRequesters[rIdx][cIdx]
                                    KeypadDigitButton(
                                        digit = d,
                                        scale = s,
                                        focusRequester = req,
                                        onFocused = { lastKeyFocusRequester = req },
                                        focusNavModifier = Modifier.focusProperties {
                                            up = if (rIdx == 1) keyFocusRequesters[0][cIdx] else FocusRequester.Cancel
                                            down = if (rIdx == 0) keyFocusRequesters[1][cIdx] else FocusRequester.Cancel
                                            left = if (cIdx > 0) keyFocusRequesters[rIdx][cIdx - 1] else FocusRequester.Cancel
                                            right = if (cIdx < 4) keyFocusRequesters[rIdx][cIdx + 1] else FocusRequester.Cancel
                                        },
                                        onClick = { submitDigit(d) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(s.dp(24f)))

                // Trustpilot badge (.badges)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(s.dp(5f))
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(s.dp(3f))) {
                        repeat(5) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(s.dp(22f))
                                    .background(Color(0xFF00B67A))
                            ) {
                                Text(
                                    text = "★",
                                    style = TextStyle(
                                        fontSize = s.sp(15f),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                    Text(
                        text = "4.386 reseñas",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(26f),
                            color = Color.White,
                            shadow = Shadow(Color(0x99000000), Offset(0f, 2f), 6f)
                        )
                    )
                    Text(
                        text = "TRUSTPILOT",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = s.sp(14f),
                            letterSpacing = s.sp(3f),
                            color = Color(0xFFB8C4E6)
                        )
                    )
                }
            }
        }

        // Layer 5B: Universe Selection Grid (.in-sec)
        AnimatedVisibility(
            visible = isUniverseStep,
            enter = fadeIn(tween(500, delayMillis = 250)) + scaleIn(initialScale = 0.94f, animationSpec = tween(500)),
            exit = fadeOut(tween(400)),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = s.dp(if (isPortrait) 270f else 250f))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(s.dp(24f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "¿Cuál es tu Universo Favorito?",
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(44f),
                        color = Color.White,
                        shadow = Shadow(Color.Black, Offset(0f, 3f), 14f)
                    )
                )

                val cols = if (isPortrait) 3 else 6
                val chunked = DASHBOARD_UNIVERSES.chunked(cols)
                Column(verticalArrangement = Arrangement.spacedBy(s.dp(18f))) {
                    chunked.forEachIndexed { rIdx, rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(s.dp(18f))) {
                            rowItems.forEachIndexed { cIdx, uni ->
                                val flatIdx = rIdx * cols + cIdx
                                val req = uniFocusRequesters[flatIdx]
                                val totalRows = chunked.size
                                UniverseCardButton(
                                    universe = uni,
                                    scale = s,
                                    focusRequester = req,
                                    onFocused = { lastUniverseFocusRequester = req },
                                    focusNavModifier = Modifier.focusProperties {
                                        up = if (rIdx > 0) uniFocusRequesters[(rIdx - 1) * cols + cIdx] else FocusRequester.Cancel
                                        down = if (rIdx < totalRows - 1) {
                                            val targetIdx = ((rIdx + 1) * cols + cIdx).coerceAtMost(DASHBOARD_UNIVERSES.lastIndex)
                                            uniFocusRequesters[targetIdx]
                                        } else FocusRequester.Cancel
                                        left = if (cIdx > 0) uniFocusRequesters[flatIdx - 1] else FocusRequester.Cancel
                                        right = if (cIdx < rowItems.lastIndex) uniFocusRequesters[flatIdx + 1] else FocusRequester.Cancel
                                    },
                                    onClick = {
                                        if (!isFadingOut) {
                                            isFadingOut = true
                                            scope.launch {
                                                delay(420)
                                                onIntroComplete(uni)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: Int,
    scale: StageScale,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    focusNavModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val isGamepadMode by InputModeController.isGamepadMode.collectAsStateWithLifecycle()
    var isFocused by remember { mutableStateOf(false) }
    val nodeToken = remember { System.identityHashCode(Any()) }
    DisposableEffect(nodeToken) {
        onDispose { InputModeController.updateNodeFocus(nodeToken, false) }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val active = isFocused || (!isGamepadMode && isHovered)

    val liftScale by animateFloatAsState(
        targetValue = if (active) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "key_scale_$digit"
    )

    val bgBrush = if (active) {
        Brush.verticalGradient(listOf(Color(0xFFFFD75A), Color(0xFFFFB300)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF4A4F68), Color(0xFF2C3046)))
    }
    val borderColor = if (active) Color(0xFFFFF3B0) else Color(0xFF5D6283)
    val textColor = if (active) Color(0xFF2A2008) else Color.White

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = scale.dp(86f), height = scale.dp(64f))
            .graphicsLayer {
                scaleX = liftScale
                scaleY = liftScale
                translationY = if (active) -scale.dp(3f).value else 0f
            }
            .shadow(scale.dp(5f), RoundedCornerShape(scale.dp(18f)), ambientColor = Color(0xFF14172A))
            .clip(RoundedCornerShape(scale.dp(18f)))
            .background(bgBrush)
            .border(scale.dp(3f), borderColor, RoundedCornerShape(scale.dp(18f)))
            .focusRequester(focusRequester)
            .then(focusNavModifier)
            .onFocusChanged {
                isFocused = it.isFocused
                InputModeController.updateNodeFocus(nodeToken, it.isFocused)
                if (it.isFocused) onFocused()
            }
            .hoverable(interactionSource, enabled = !isGamepadMode)
            .pointerHoverIcon(
                if (!isGamepadMode) CustomPointerIcons.getComposeHand(context)
                else CustomPointerIcons.getNullComposePointer(context)
            )
            .focusable()
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag("intro_key_$digit")
    ) {
        Text(
            text = digit.toString(),
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = scale.sp(32f),
                color = textColor
            )
        )
    }
}

@Composable
private fun UniverseCardButton(
    universe: DashboardUniverse,
    scale: StageScale,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    focusNavModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val isGamepadMode by InputModeController.isGamepadMode.collectAsStateWithLifecycle()
    var isFocused by remember { mutableStateOf(false) }
    val nodeToken = remember { System.identityHashCode(Any()) }
    DisposableEffect(nodeToken) {
        onDispose { InputModeController.updateNodeFocus(nodeToken, false) }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val active = isFocused || (!isGamepadMode && isHovered)

    val animScale by animateFloatAsState(
        targetValue = if (active) 1.07f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 400f),
        label = "uni_scale_${universe.avatarKey}"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .size(width = scale.dp(148f), height = scale.dp(202f))
            .graphicsLayer {
                scaleX = animScale
                scaleY = animScale
                translationY = if (active) -scale.dp(6f).value else 0f
            }
            .clip(RoundedCornerShape(scale.dp(24f)))
            .background(Brush.linearGradient(listOf(universe.c1, universe.c2)))
            .border(
                width = if (active) scale.dp(3.5f) else scale.dp(2f),
                color = if (active) Color.White else universe.ring,
                shape = RoundedCornerShape(scale.dp(24f))
            )
            .focusRequester(focusRequester)
            .then(focusNavModifier)
            .onFocusChanged {
                isFocused = it.isFocused
                InputModeController.updateNodeFocus(nodeToken, it.isFocused)
                if (it.isFocused) onFocused()
            }
            .hoverable(interactionSource, enabled = !isGamepadMode)
            .pointerHoverIcon(
                if (!isGamepadMode) CustomPointerIcons.getComposeHand(context)
                else CustomPointerIcons.getNullComposePointer(context)
            )
            .focusable()
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(top = scale.dp(12f), start = scale.dp(6f), end = scale.dp(6f))
            .testTag("universe_card_${universe.avatarKey}")
    ) {
        Box(
            modifier = Modifier
                .size(scale.dp(114f))
                .clip(CircleShape)
                .background(Color.White)
                .border(scale.dp(5f), universe.ring, CircleShape)
        ) {
            DashboardImage(
                source = "i2/a_${universe.avatarKey}.webp",
                contentDescription = universe.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(scale.dp(6f)))
        Text(
            text = universe.name,
            maxLines = 1,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = scale.sp(20f),
                color = Color.White
            )
        )
        Text(
            text = universe.subtitle,
            maxLines = 1,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = scale.sp(14f),
                color = universe.ring
            )
        )
    }
}
