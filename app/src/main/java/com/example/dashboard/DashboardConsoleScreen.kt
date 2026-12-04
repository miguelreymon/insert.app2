package com.example.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.InputModeController
import com.example.data.SupabaseGamesRepository
import com.example.model.GameInfo
import com.example.ui.theme.DosisFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

@Composable
fun DashboardConsoleScreen(
    initialConsoleKey: String,
    themeConfig: DashboardThemeConfig,
    isExternalOverlayOpen: Boolean = false,
    externalFocusRestoreTick: Int = 0,
    onClose: () -> Unit,
    onLaunchGame: (LaunchRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val consoles = remember(context) { DashboardRepository.getConsoles(context) }

    var activeConsoleKey by remember(initialConsoleKey) { mutableStateOf(initialConsoleKey) }
    val console = remember(activeConsoleKey, consoles) {
        consoles.firstOrNull { it.key == activeConsoleKey } ?: consoles.firstOrNull()
    } ?: return

    val supabaseGames by SupabaseGamesRepository.gamesList.collectAsStateWithLifecycle()
    val isSupabaseLoading by SupabaseGamesRepository.isLoading.collectAsStateWithLifecycle()

    val consoleSupabaseGames = remember(activeConsoleKey, supabaseGames) {
        gamesForDashboardConsole(activeConsoleKey, supabaseGames)
    }
    val rowsOfSupabaseGames = remember(consoleSupabaseGames) {
        consoleSupabaseGames.chunked(4)
    }

    val hasTop = console.topGames.isNotEmpty()
    val top4ItemIdx = if (hasTop) 1 else -1
    val topLibItemIdx = if (hasTop) 2 else -1
    val allHeaderItemIdx = if (hasTop) 3 else 1
    val allRowsStartItemIdx = allHeaderItemIdx + 1

    var featuredIndex by remember(activeConsoleKey) { mutableIntStateOf(0) }
    var showLoader by remember { mutableStateOf(true) }
    val loaderBarProgress = remember { Animatable(0f) }

    val listState = rememberLazyListState()
    val railScrollState = rememberScrollState()
    val topRowFocusRequesters = remember { List(4) { FocusRequester() } }
    val firstTopFocusRequester = topRowFocusRequesters[0]
    val featCardFocusRequester = remember { FocusRequester() }
    val topLibFocusRequesters = remember { List(4) { FocusRequester() } }
    val allRowFocusRequesters = remember(console.key, rowsOfSupabaseGames.size) {
        List(rowsOfSupabaseGames.size) { List(4) { FocusRequester() } }
    }
    val railFocusRequesters = remember(consoles.size) { List(consoles.size + 1) { FocusRequester() } }
    val activeRailIdx = (consoles.indexOfFirst { it.key == activeConsoleKey }.coerceAtLeast(0)) + 1
    val railActiveFocusRequester = railFocusRequesters[activeRailIdx]

    var lastMainItemIdx by remember(activeConsoleKey) { mutableIntStateOf(if (hasTop) top4ItemIdx else allRowsStartItemIdx) }
    var lastMainColIdx by remember(activeConsoleKey) { mutableIntStateOf(0) }
    var lastMainFocusTarget by remember(activeConsoleKey) { mutableStateOf<FocusRequester?>(null) }
    var isFocusInRail by remember(activeConsoleKey) { mutableStateOf(false) }

    BackHandler {
        onClose()
    }

    fun focusRightRail(): Boolean {
        isFocusInRail = true
        return runCatching { railActiveFocusRequester.requestFocus() }.isSuccess
    }

    fun focusBackToCoversFromRail(): Boolean {
        isFocusInRail = false
        val savedTarget = lastMainFocusTarget
        if (savedTarget != null && runCatching { savedTarget.requestFocus() }.isSuccess) {
            return true
        }
        val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
        for (visIdx in visibleIndices) {
            when {
                visIdx >= allRowsStartItemIdx && rowsOfSupabaseGames.isNotEmpty() -> {
                    val rIdx = (visIdx - allRowsStartItemIdx).coerceIn(0, rowsOfSupabaseGames.lastIndex)
                    val cIdx = lastMainColIdx.coerceIn(0, rowsOfSupabaseGames[rIdx].lastIndex)
                    if (runCatching { allRowFocusRequesters[rIdx][cIdx].requestFocus() }.isSuccess) {
                        return true
                    }
                }
                visIdx == topLibItemIdx && hasTop -> {
                    val cIdx = lastMainColIdx.coerceIn(0, (console.topGames.size - 1).coerceIn(0, 3))
                    if (runCatching { topLibFocusRequesters[cIdx].requestFocus() }.isSuccess) {
                        return true
                    }
                }
                visIdx == top4ItemIdx && hasTop -> {
                    if (runCatching { featCardFocusRequester.requestFocus() }.isSuccess) {
                        return true
                    }
                }
            }
        }
        scope.launch {
            val targetScroll = lastMainItemIdx.coerceAtLeast(0)
            listState.animateScrollToItem(targetScroll)
            delay(70)
            val fallback = when {
                hasTop && targetScroll <= top4ItemIdx -> featCardFocusRequester
                hasTop && targetScroll == topLibItemIdx -> topLibFocusRequesters[lastMainColIdx.coerceIn(0, (console.topGames.size - 1).coerceIn(0, 3))]
                rowsOfSupabaseGames.isNotEmpty() -> {
                    val rIdx = (targetScroll - allRowsStartItemIdx).coerceIn(0, rowsOfSupabaseGames.lastIndex)
                    allRowFocusRequesters[rIdx][lastMainColIdx.coerceIn(0, rowsOfSupabaseGames[rIdx].lastIndex)]
                }
                else -> firstTopFocusRequester
            }
            runCatching { fallback.requestFocus() }
        }
        return true
    }

    fun restoreConsoleFocus(): Boolean {
        if (isFocusInRail) {
            if (runCatching { railActiveFocusRequester.requestFocus() }.isSuccess) return true
        }
        return focusBackToCoversFromRail()
    }

    LaunchedEffect(externalFocusRestoreTick) {
        if (externalFocusRestoreTick > 0 && !showLoader) {
            delay(90)
            restoreConsoleFocus()
        }
    }

    DisposableEffect(isExternalOverlayOpen, activeConsoleKey) {
        val restorer = { restoreConsoleFocus() }
        if (!isExternalOverlayOpen) {
            InputModeController.currentFocusRestorer = restorer
        }
        onDispose {
            if (!isExternalOverlayOpen && InputModeController.currentFocusRestorer === restorer) {
                InputModeController.currentFocusRestorer = null
            }
        }
    }

    // Loader curtain when opening or switching consoles
    LaunchedEffect(activeConsoleKey) {
        showLoader = true
        isFocusInRail = false
        featuredIndex = 0
        listState.scrollToItem(0)
        loaderBarProgress.snapTo(0f)
        loaderBarProgress.animateTo(1f, tween(520, easing = LinearEasing))
        showLoader = false
        delay(80)
        val initialTarget = when {
            hasTop -> firstTopFocusRequester
            rowsOfSupabaseGames.isNotEmpty() -> {
                listState.scrollToItem(allHeaderItemIdx)
                delay(40)
                allRowFocusRequesters[0][0]
            }
            else -> railActiveFocusRequester
        }
        lastMainFocusTarget = initialTarget
        for (attempt in 0 until 6) {
            if (runCatching { initialTarget.requestFocus() }.isSuccess) break
            delay(50)
        }
    }

    // Auto-rotate featured TOP 4 game every 7s (matching feat() in index.html)
    LaunchedEffect(activeConsoleKey, featuredIndex, console.topGames.size) {
        if (console.topGames.size > 1) {
            delay(7000)
            featuredIndex = (featuredIndex + 1) % console.topGames.size
        }
    }

    val isLight = themeConfig.isLight
    val baseBg = if (isLight) Color(0xFFEEF2F8) else console.bgColor
    val textPrimary = if (isLight) Color(0xFF1D1F26) else Color.White
    val textMuted = if (isLight) Color(0xFF5D6373) else Color(0xFF9AA4AD)
    val panelBg = if (isLight) Color(0xDBFFFFFF) else Color(0xD108080C)
    val panelBorder = if (isLight) Color(0x1A101828) else Color(0x1AFFFFFF)
    val railBg = if (isLight) Color(0xE0FFFFFF) else Color(0xD10E0E12)
    val wmColor = if (isLight) Color(0x0E101828) else Color(0x0DFFFFFF)

    val iconAsset = remember(console.iconKey) { DashboardRepository.getImgAsset(context, console.iconKey) }

    fun triggerTopGameLaunch(topGame: DashboardTopGame, rect: Rect?) {
        val match = findSupabaseGameMatch(topGame.title, console.key, supabaseGames)
        val coverSrc = topGame.coverAsset ?: topGame.coverUrl.takeIf { it.isNotBlank() } ?: match?.coverUrl
        onLaunchGame(
            LaunchRequest(
                title = match?.title ?: topGame.title,
                emulatorName = console.name,
                consoleKey = console.key,
                iconAsset = iconAsset,
                c1 = console.s1,
                c2 = console.s2,
                coverSource = coverSrc,
                sourceRectPx = rect,
                supabaseGame = match
            )
        )
    }

    fun triggerSupabaseGameLaunch(game: GameInfo, rect: Rect?) {
        onLaunchGame(
            LaunchRequest(
                title = game.title,
                emulatorName = console.name,
                consoleKey = console.key,
                iconAsset = iconAsset,
                c1 = console.s1,
                c2 = console.s2,
                coverSource = game.coverUrl,
                sourceRectPx = rect,
                supabaseGame = game
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
            .testTag("dashboard_console_screen")
    ) {
        val u = min(maxWidth.value / 1920f, maxHeight.value / 1080f)
        val s = remember(u) { StageScale(u) }
        val maxW = maxWidth
        val maxH = maxHeight

        // Atmospheric console radial background (.cp-scroll)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isLight) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFF4F7FB),
                                Color(0xFFE3E8F0)
                            )
                        )
                    } else {
                        Brush.verticalGradient(listOf(console.bgColor, Color(0xFF0A0A0C)))
                    }
                )
                .background(
                    Brush.radialGradient(
                        colors = listOf(console.glow1, Color.Transparent),
                        center = Offset(maxW.value * 1.4f, maxH.value * 0.45f),
                        radius = maxW.value * 1.2f
                    )
                )
                .background(
                    Brush.radialGradient(
                        colors = listOf(console.glow2, Color.Transparent),
                        center = Offset(maxW.value * 0.3f, maxH.value * 1.6f),
                        radius = maxW.value * 1.0f
                    )
                )
        )

        CompositionLocalProvider(LocalDashboardFocusEnabled provides (!isExternalOverlayOpen && !showLoader)) {
            Box(modifier = Modifier.fillMaxSize()) {

        // Main smooth scrollable LazyColumn
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = s.dp(120f)),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. HERO SECTION (.cp-hero)
            item(key = "hero_${console.key}") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(s.dp(520f))
                ) {
                    // Watermark (.cp-wm)
                    Text(
                        text = console.watermark,
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(380f),
                            letterSpacing = s.sp(-10f),
                            color = wmColor
                        ),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = s.dp(6f))
                    )

                    // Right character render (.cp-char)
                    val charSrc = console.charAsset ?: console.charUrl
                    if (!charSrc.isNullOrBlank()) {
                        val isArcadeHero = charSrc == "res:arcade_hero"
                        DashboardImage(
                            source = charSrc,
                            contentDescription = console.name,
                            contentScale = if (isArcadeHero) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = s.dp(110f), bottom = if (isArcadeHero) s.dp(20f) else 0.dp)
                                .then(
                                    if (isArcadeHero) {
                                        Modifier
                                            .height(s.dp(460f))
                                            .width(s.dp(345f))
                                            .clip(RoundedCornerShape(s.dp(32f)))
                                            .border(s.dp(2f), console.s1.copy(alpha = 0.65f), RoundedCornerShape(s.dp(32f)))
                                    } else {
                                        Modifier
                                            .height(s.dp(490f))
                                            .width(s.dp(680f))
                                    }
                                )
                        )
                    }

                    // Left console info (.cp-info)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(s.dp(18f)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = s.dp(120f), bottom = s.dp(32f), end = s.dp(680f))
                    ) {
                        // Tags row (.cp-tags)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(16f))
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(s.dp(80f))
                                    .clip(RoundedCornerShape(s.dp(22f)))
                                    .background(if (isLight) Color.White else Color(0xFF12121A))
                                    .border(s.dp(2f), console.s1, RoundedCornerShape(s.dp(22f)))
                            ) {
                                DashboardImage(
                                    source = iconAsset,
                                    modifier = Modifier.size(s.dp(56f)),
                                    contentScale = ContentScale.Fit
                                )
                            }

                            if (!console.hideMakerChip && console.year > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(s.dp(12f)))
                                        .background(if (isLight) Color.White else Color(0xFF0B0B10))
                                        .border(
                                            s.dp(1f),
                                            if (isLight) Color(0x28101828) else Color(0x2EFFFFFF),
                                            RoundedCornerShape(s.dp(12f))
                                        )
                                        .padding(horizontal = s.dp(18f), vertical = s.dp(9f))
                                ) {
                                    Text(
                                        text = "${console.maker} · ${console.year}".uppercase(),
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(19f),
                                            letterSpacing = s.sp(2f),
                                            color = textPrimary
                                        )
                                    )
                                }
                            }
                        }

                        Text(
                            text = console.name,
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = s.sp(112f),
                                lineHeight = s.sp(112f),
                                letterSpacing = s.sp(-2f),
                                color = textPrimary
                            )
                        )

                        Text(
                            text = console.tagline,
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = s.sp(27f),
                                color = textMuted
                            )
                        )
                    }
                }
            }

            // 2. TOP 4 LIST + FEATURED CARD (.cp-top)
            if (console.topGames.isNotEmpty()) {
                item(key = "top4_${console.key}") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(s.dp(28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(s.dp(640f))
                            .padding(start = s.dp(118f), end = s.dp(130f))
                    ) {
                        // Left TOP 4 List (.cp-list)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(s.dp(12f)),
                            modifier = Modifier
                                .width(s.dp(430f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(s.dp(36f)))
                                .background(panelBg)
                                .border(s.dp(1f), panelBorder, RoundedCornerShape(s.dp(36f)))
                                .padding(horizontal = s.dp(22f), vertical = s.dp(24f))
                        ) {
                            Text(
                                text = "TOP 4 · ${console.shortName.uppercase()}",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(23f),
                                    letterSpacing = s.sp(3f),
                                    color = textPrimary
                                ),
                                modifier = Modifier.padding(start = s.dp(10f))
                            )

                            console.topGames.forEachIndexed { idx, g ->
                                val isSel = idx == featuredIndex
                                val rowBg = when {
                                    isLight && isSel -> Color.White
                                    isLight -> Color(0x0D101828)
                                    isSel -> Color(0x1AFFFFFF)
                                    else -> Color(0x0FFFFFFF)
                                }
                                val rowReq = topRowFocusRequesters.getOrElse(idx) { firstTopFocusRequester }
                                val isLastTopRow = idx == console.topGames.lastIndex
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .alpha(if (isSel) 1f else 0.65f)
                                        .clip(RoundedCornerShape(s.dp(24f)))
                                        .background(rowBg)
                                        .onPreviewKeyEvent { ev ->
                                            if (ev.type == KeyEventType.KeyDown) {
                                                if (idx == 0 && ev.key == Key.DirectionUp) {
                                                    if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                                                        scope.launch { listState.animateScrollToItem(0) }
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                if (isLastTopRow && ev.key == Key.DirectionDown) {
                                                    scope.launch {
                                                        listState.animateScrollToItem(topLibItemIdx)
                                                        delay(70)
                                                        runCatching { topLibFocusRequesters[0].requestFocus() }
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                            }
                                            false
                                        }
                                        .focusProperties {
                                            left = FocusRequester.Cancel
                                            right = featCardFocusRequester
                                            if (idx == 0) {
                                                up = FocusRequester.Cancel
                                            }
                                        }
                                        .dashboardFocusable(
                                            accentColor = if (isLight) console.s1 else Color.White,
                                            cornerRadius = s.dp(24f),
                                            focusScale = 1.03f,
                                            focusRequester = rowReq,
                                            onFocused = {
                                                isFocusInRail = false
                                                featuredIndex = idx
                                                lastMainItemIdx = top4ItemIdx
                                                lastMainColIdx = 0
                                                lastMainFocusTarget = rowReq
                                            },
                                            onClick = { featuredIndex = idx }
                                        )
                                        .padding(horizontal = s.dp(14f), vertical = s.dp(10f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(s.dp(14f)),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(
                                                    width = if (console.key == "nes") s.dp(62f) else s.dp(82f),
                                                    height = if (console.key == "nes") s.dp(86f) else s.dp(82f)
                                                )
                                                .clip(RoundedCornerShape(s.dp(18f)))
                                                .background(Brush.linearGradient(listOf(console.s1, console.s2)))
                                                .border(s.dp(3f), console.s2, RoundedCornerShape(s.dp(18f)))
                                        ) {
                                            DashboardImage(
                                                source = g.coverAsset ?: g.coverUrl,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "#${idx + 1} TOP",
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = s.sp(16f),
                                                    letterSpacing = s.sp(2.5f),
                                                    color = console.s2
                                                )
                                            )
                                            Text(
                                                text = g.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = s.sp(24f),
                                                    color = textPrimary
                                                )
                                            )
                                            Text(
                                                text = "${g.genre} · ${g.year}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = s.sp(18f),
                                                    color = textMuted
                                                )
                                            )
                                        }
                                    }

                                    // Active 7s progress line at bottom (.pb)
                                    if (isSel) {
                                        TopRowProgressBar(
                                            keyToken = "${console.key}_$featuredIndex",
                                            color = console.s2,
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .height(s.dp(4f))
                                                .clip(RoundedCornerShape(s.dp(4f)))
                                        )
                                    }
                                }
                            }
                        }

                        // Right Featured Game Card (.cp-feat)
                        val featGame = console.topGames.getOrElse(featuredIndex) { console.topGames.first() }
                        var featBounds by remember { mutableStateOf<Rect?>(null) }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .onGloballyPositioned { featBounds = it.boundsInWindow() }
                                .clip(RoundedCornerShape(s.dp(40f)))
                                .background(Color(0xFF111111))
                                .border(s.dp(1f), panelBorder, RoundedCornerShape(s.dp(40f)))
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown) {
                                        when (ev.key) {
                                            Key.DirectionUp -> {
                                                if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                                                    scope.launch { listState.animateScrollToItem(0) }
                                                }
                                                return@onPreviewKeyEvent true
                                            }
                                            Key.DirectionDown -> {
                                                scope.launch {
                                                    listState.animateScrollToItem(topLibItemIdx)
                                                    delay(70)
                                                    val targetCol = 2.coerceAtMost((console.topGames.size - 1).coerceIn(0, 3))
                                                    runCatching { topLibFocusRequesters[targetCol].requestFocus() }
                                                }
                                                return@onPreviewKeyEvent true
                                            }
                                            Key.DirectionRight -> {
                                                focusRightRail()
                                                return@onPreviewKeyEvent true
                                            }
                                            else -> Unit
                                        }
                                    }
                                    false
                                }
                                .focusProperties {
                                    up = FocusRequester.Cancel
                                    left = topRowFocusRequesters[featuredIndex.coerceIn(0, (console.topGames.size - 1).coerceAtLeast(0))]
                                    right = railActiveFocusRequester
                                }
                                .dashboardFocusable(
                                    accentColor = if (isLight) console.s1 else Color.White,
                                    cornerRadius = s.dp(40f),
                                    focusScale = 1.015f,
                                    focusRequester = featCardFocusRequester,
                                    onFocused = {
                                        isFocusInRail = false
                                        lastMainItemIdx = top4ItemIdx
                                        lastMainColIdx = 2
                                        lastMainFocusTarget = featCardFocusRequester
                                    },
                                    onClick = { triggerTopGameLaunch(featGame, featBounds) }
                                )
                        ) {
                            AnimatedContent(
                                targetState = featGame,
                                transitionSpec = { fadeIn(tween(450)) togetherWith fadeOut(tween(300)) },
                                label = "feat_game_anim"
                            ) { fg ->
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Blurred cover backdrop
                                    DashboardImage(
                                        source = fg.coverAsset ?: fg.coverUrl,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .blur(22.dp)
                                            .graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }
                                    )
                                    // Screenshot if present
                                    val shotSrc = fg.shotAsset ?: fg.shotUrl
                                    if (!shotSrc.isNullOrBlank()) {
                                        DashboardImage(
                                            source = shotSrc,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    // Gradient scrim (.sh)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.horizontalGradient(
                                                    0f to Color(0xCC000000),
                                                    0.55f to Color(0x59000000),
                                                    1f to Color(0x0D000000)
                                                )
                                            )
                                            .background(
                                                Brush.verticalGradient(
                                                    0f to Color.Transparent,
                                                    0.55f to Color.Transparent,
                                                    1f to Color(0xEB08080A)
                                                )
                                            )
                                    )

                                    Column(
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = s.dp(54f), vertical = s.dp(36f))
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(s.dp(12f))) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color(0xCC0A0A0E))
                                                    .border(s.dp(1f), Color(0x33FFFFFF), CircleShape)
                                                    .padding(horizontal = s.dp(20f), vertical = s.dp(9f))
                                            ) {
                                                Text(
                                                    text = "#${featuredIndex + 1} EN ${console.shortName.uppercase()}",
                                                    style = TextStyle(
                                                        fontFamily = DosisFontFamily,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = s.sp(21f),
                                                        letterSpacing = s.sp(2.5f),
                                                        color = Color.White
                                                    )
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(console.badgeBg)
                                                    .padding(horizontal = s.dp(20f), vertical = s.dp(9f))
                                            ) {
                                                Text(
                                                    text = (fg.badge ?: fg.genre).uppercase(),
                                                    style = TextStyle(
                                                        fontFamily = DosisFontFamily,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = s.sp(21f),
                                                        letterSpacing = s.sp(2.5f),
                                                        color = Color.White
                                                    )
                                                )
                                            }
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(s.dp(10f))) {
                                            Text(
                                                text = fg.title,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = s.sp(78f),
                                                    lineHeight = s.sp(80f),
                                                    letterSpacing = s.sp(-1.5f),
                                                    color = Color.White
                                                )
                                            )
                                            Text(
                                                text = "${fg.year} · ${fg.developer}",
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = s.sp(26f),
                                                    color = console.s2
                                                )
                                            )
                                            Text(
                                                text = fg.synopsis,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = s.sp(24f),
                                                    lineHeight = s.sp(32f),
                                                    color = Color(0xFFE3E8EE)
                                                ),
                                                modifier = Modifier.width(s.dp(860f))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. TOP BIBLIOTECA (.cp-lib)
            if (console.topGames.isNotEmpty()) {
                item(key = "toplib_${console.key}") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = s.dp(118f), end = s.dp(118f), top = s.dp(62f))
                    ) {
                        SectionHeaderRow(
                            pillText = "TOP",
                            titleText = "BIBLIOTECA",
                            subtitleText = console.name,
                            console = console,
                            textPrimary = textPrimary,
                            scale = s
                        )
                        Spacer(modifier = Modifier.height(s.dp(34f)))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(s.dp(20f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val isNesCovers = console.key == "nes"
                            console.topGames.take(4).forEachIndexed { idx, g ->
                                var itemBounds by remember { mutableStateOf<Rect?>(null) }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(if (isNesCovers) s.dp(344f) else s.dp(268f))
                                        .onGloballyPositioned { itemBounds = it.boundsInWindow() }
                                ) {
                                    // Giant stroked rank number (.num)
                                    Text(
                                        text = "${idx + 1}",
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(290f),
                                            color = if (isLight) Color.White else Color(0xFF0F0F16),
                                            drawStyle = Stroke(width = s.dp(10f).value, join = StrokeJoin.Round)
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .offset(x = s.dp(4f), y = s.dp(22f))
                                    )
                                    Text(
                                        text = "${idx + 1}",
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(290f),
                                            color = if (isLight) Color.White else Color(0xFF0F0F16)
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .offset(x = s.dp(4f), y = s.dp(22f))
                                    )

                                    val libReq = topLibFocusRequesters[idx]
                                    val lastTopIdx = console.topGames.take(4).lastIndex.coerceAtLeast(0)
                                    // Square cover card (.pc)
                                    ConsolePosterCard(
                                        title = g.title,
                                        badgeLabel = "TOP",
                                        badgeValue = "${idx + 1}",
                                        coverSource = g.coverAsset ?: g.coverUrl,
                                        console = console,
                                        isLight = isLight,
                                        scale = s,
                                        focusRequester = libReq,
                                        onFocused = {
                                            isFocusInRail = false
                                            lastMainItemIdx = topLibItemIdx
                                            lastMainColIdx = idx
                                            lastMainFocusTarget = libReq
                                        },
                                        onClick = { triggerTopGameLaunch(g, itemBounds) },
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .size(
                                                width = if (isNesCovers) s.dp(242f) else s.dp(256f),
                                                height = if (isNesCovers) s.dp(336f) else s.dp(256f)
                                            )
                                            .onPreviewKeyEvent { ev ->
                                                if (ev.type == KeyEventType.KeyDown) {
                                                    when (ev.key) {
                                                        Key.DirectionLeft -> {
                                                            if (idx > 0) {
                                                                runCatching { topLibFocusRequesters[idx - 1].requestFocus() }
                                                            }
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        Key.DirectionRight -> {
                                                            if (idx < lastTopIdx) {
                                                                runCatching { topLibFocusRequesters[idx + 1].requestFocus() }
                                                            } else {
                                                                focusRightRail()
                                                            }
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        Key.DirectionUp -> {
                                                            scope.launch {
                                                                listState.animateScrollToItem(top4ItemIdx)
                                                                delay(70)
                                                                val target = if (idx <= 1) {
                                                                    topRowFocusRequesters[lastTopIdx.coerceAtMost(topRowFocusRequesters.lastIndex)]
                                                                } else {
                                                                    featCardFocusRequester
                                                                }
                                                                runCatching { target.requestFocus() }
                                                            }
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        Key.DirectionDown -> {
                                                            if (rowsOfSupabaseGames.isNotEmpty()) {
                                                                val targetCol = idx.coerceAtMost(rowsOfSupabaseGames[0].lastIndex)
                                                                scope.launch {
                                                                    listState.animateScrollToItem(allHeaderItemIdx)
                                                                    delay(70)
                                                                    runCatching { allRowFocusRequesters[0][targetCol].requestFocus() }
                                                                }
                                                            }
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        else -> Unit
                                                    }
                                                }
                                                false
                                            }
                                            .focusProperties {
                                                if (rowsOfSupabaseGames.isEmpty()) down = FocusRequester.Cancel
                                                if (idx == 0) left = FocusRequester.Cancel
                                                if (idx == lastTopIdx) right = railActiveFocusRequester
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. TODOS LOS JUEGOS · LIVE FROM SUPABASE (.cp-lib.cp-all)
            item(key = "all_header_${console.key}") {
                val subText = when {
                    isSupabaseLoading && consoleSupabaseGames.isEmpty() -> "cargando…"
                    else -> "${consoleSupabaseGames.size} juegos"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = s.dp(118f), end = s.dp(118f), top = s.dp(46f), bottom = s.dp(24f))
                ) {
                    SectionHeaderRow(
                        pillText = "TODOS",
                        titleText = "LOS JUEGOS",
                        subtitleText = "${console.name} · $subText",
                        console = console,
                        textPrimary = textPrimary,
                        scale = s
                    )
                    if (consoleSupabaseGames.isEmpty()) {
                        Spacer(modifier = Modifier.height(s.dp(24f)))
                        Text(
                            text = if (isSupabaseLoading) "Cargando juegos desde Supabase…" else "Aún no hay juegos registrados en Supabase para esta consola.",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = s.sp(26f),
                                color = textPrimary.copy(alpha = 0.7f)
                            )
                        )
                    }
                }
            }

            items(rowsOfSupabaseGames.size, key = { rIdx -> rowsOfSupabaseGames[rIdx].joinToString("|") { it.title } }) { rIdx ->
                val rowGames = rowsOfSupabaseGames[rIdx]
                val isFirstRow = rIdx == 0
                val isLastRow = rIdx == rowsOfSupabaseGames.lastIndex
                Row(
                    horizontalArrangement = Arrangement.spacedBy(s.dp(24f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = s.dp(118f), end = s.dp(118f), bottom = s.dp(24f))
                ) {
                    rowGames.forEachIndexed { colIdx, game ->
                        var cardBounds by remember { mutableStateOf<Rect?>(null) }
                        val cardReq = allRowFocusRequesters[rIdx][colIdx]
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned { cardBounds = it.boundsInWindow() }
                        ) {
                            ConsolePosterCard(
                                title = game.title,
                                badgeLabel = if (game.year.isNotBlank()) "AÑO" else null,
                                badgeValue = game.year.take(4),
                                coverSource = game.coverUrl,
                                console = console,
                                isLight = isLight,
                                scale = s,
                                focusRequester = cardReq,
                                onFocused = {
                                    isFocusInRail = false
                                    lastMainItemIdx = allRowsStartItemIdx + rIdx
                                    lastMainColIdx = colIdx
                                    lastMainFocusTarget = cardReq
                                },
                                onClick = { triggerSupabaseGameLaunch(game, cardBounds) },
                                modifier = Modifier
                                    .size(
                                        width = if (console.key == "nes") s.dp(248f) else s.dp(256f),
                                        height = if (console.key == "nes") s.dp(348f) else s.dp(256f)
                                    )
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type == KeyEventType.KeyDown) {
                                            when (ev.key) {
                                                Key.DirectionLeft -> {
                                                    if (colIdx > 0) {
                                                        runCatching { allRowFocusRequesters[rIdx][colIdx - 1].requestFocus() }
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.DirectionRight -> {
                                                    if (colIdx < rowGames.lastIndex) {
                                                        runCatching { allRowFocusRequesters[rIdx][colIdx + 1].requestFocus() }
                                                    } else {
                                                        focusRightRail()
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.DirectionDown -> {
                                                    if (!isLastRow) {
                                                        val targetCol = colIdx.coerceAtMost(rowsOfSupabaseGames[rIdx + 1].lastIndex)
                                                        val nextReq = allRowFocusRequesters[rIdx + 1][targetCol]
                                                        val nextItemIndex = allRowsStartItemIdx + rIdx + 1
                                                        val visible = listState.layoutInfo.visibleItemsInfo
                                                        val isComfortable = visible.any {
                                                            it.index == nextItemIndex &&
                                                                it.offset + it.size <= listState.layoutInfo.viewportEndOffset
                                                        }
                                                        if (isComfortable && runCatching { nextReq.requestFocus() }.isSuccess) {
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        scope.launch {
                                                            listState.animateScrollToItem((nextItemIndex - 1).coerceAtLeast(allRowsStartItemIdx))
                                                            delay(50)
                                                            runCatching { nextReq.requestFocus() }
                                                        }
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.DirectionUp -> {
                                                    if (!isFirstRow) {
                                                        val targetCol = colIdx.coerceAtMost(rowsOfSupabaseGames[rIdx - 1].lastIndex)
                                                        val prevReq = allRowFocusRequesters[rIdx - 1][targetCol]
                                                        val prevItemIndex = allRowsStartItemIdx + rIdx - 1
                                                        val visible = listState.layoutInfo.visibleItemsInfo
                                                        val isComfortable = visible.any {
                                                            it.index == prevItemIndex &&
                                                                it.offset >= listState.layoutInfo.viewportStartOffset
                                                        }
                                                        if (isComfortable && runCatching { prevReq.requestFocus() }.isSuccess) {
                                                            return@onPreviewKeyEvent true
                                                        }
                                                        scope.launch {
                                                            listState.animateScrollToItem(prevItemIndex)
                                                            delay(50)
                                                            runCatching { prevReq.requestFocus() }
                                                        }
                                                    } else {
                                                        scope.launch {
                                                            if (hasTop) {
                                                                listState.animateScrollToItem(topLibItemIdx)
                                                                delay(70)
                                                                val safeIdx = colIdx.coerceAtMost((console.topGames.size - 1).coerceIn(0, 3))
                                                                runCatching { topLibFocusRequesters[safeIdx].requestFocus() }
                                                            } else {
                                                                listState.animateScrollToItem(0)
                                                            }
                                                        }
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                else -> Unit
                                            }
                                        }
                                        false
                                    }
                                    .focusProperties {
                                        if (colIdx == 0) left = FocusRequester.Cancel
                                        if (colIdx == rowGames.lastIndex) right = railActiveFocusRequester
                                        if (isLastRow) down = FocusRequester.Cancel
                                    }
                            )
                        }
                    }
                    repeat(4 - rowGames.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // 5. RIGHT CONSOLE RAIL (.cp-rail)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(s.dp(4f)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = s.dp(26f))
                .height(maxH * 0.92f)
                .clip(RoundedCornerShape(s.dp(40f)))
                .background(railBg)
                .border(s.dp(1f), panelBorder, RoundedCornerShape(s.dp(40f)))
                .padding(horizontal = s.dp(8f), vertical = s.dp(14f))
                .verticalScroll(railScrollState)
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft) {
                        focusBackToCoversFromRail()
                        return@onPreviewKeyEvent true
                    }
                    false
                }
        ) {
            // Home button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = s.dp(50f), height = s.dp(34f))
                    .clip(CircleShape)
                    .focusProperties {
                        up = FocusRequester.Cancel
                        down = if (consoles.isNotEmpty()) railFocusRequesters[1] else FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                    .dashboardFocusable(
                        accentColor = if (isLight) console.s1 else Color.White,
                        cornerRadius = s.dp(20f),
                        focusScale = 1.12f,
                        focusRequester = railFocusRequesters[0],
                        onFocused = { isFocusInRail = true },
                        onClick = onClose
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "Inicio",
                    tint = textPrimary,
                    modifier = Modifier.size(s.dp(20f))
                )
            }

            consoles.forEachIndexed { cIdx, railConsole ->
                val railItemIdx = cIdx + 1
                val isSelected = railConsole.key == activeConsoleKey
                val railIcon = remember(railConsole.iconKey) {
                    DashboardRepository.getImgAsset(context, railConsole.iconKey)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = s.dp(50f), height = s.dp(34f))
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                if (isLight) Color(0x1A101828) else Color(0x2EFFFFFF)
                            } else Color.Transparent
                        )
                        .then(
                            if (isSelected) Modifier.border(
                                s.dp(1f),
                                if (isLight) Color(0x2E101828) else Color(0x40FFFFFF),
                                CircleShape
                            ) else Modifier
                        )
                        .focusProperties {
                            up = railFocusRequesters[railItemIdx - 1]
                            down = if (railItemIdx < consoles.size) railFocusRequesters[railItemIdx + 1] else FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        }
                        .dashboardFocusable(
                            accentColor = if (isLight) railConsole.s1 else Color.White,
                            cornerRadius = s.dp(20f),
                            focusScale = 1.12f,
                            focusRequester = railFocusRequesters[railItemIdx],
                            onFocused = { isFocusInRail = true },
                            onClick = { activeConsoleKey = railConsole.key }
                        )
                ) {
                    DashboardImage(
                        source = railIcon,
                        contentDescription = railConsole.name,
                        modifier = Modifier.size(s.dp(22f)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
            } // end CompositionLocalProvider inner Box
        } // end CompositionLocalProvider

        // 6. BRIEF EMULATOR LOADING OVERLAY (.cp-load)
        if (showLoader) {
            val bounceTransition = rememberInfiniteTransition(label = "cp_load_bounce")
            val bounceY by bounceTransition.animateFloat(
                initialValue = 0f,
                targetValue = -14f,
                animationSpec = infiniteRepeatable(
                    animation = tween(500, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "ld_ic_bounce"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(baseBg)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(console.glow1, Color.Transparent),
                            center = Offset(maxW.value, maxH.value * 0.85f),
                            radius = maxW.value * 0.9f
                        )
                    )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(s.dp(150f))
                        .graphicsLayer { translationY = bounceY }
                        .clip(RoundedCornerShape(s.dp(40f)))
                        .background(if (isLight) Color.White else Color(0xFF12121A))
                        .border(s.dp(3f), console.s1, RoundedCornerShape(s.dp(40f)))
                ) {
                    DashboardImage(
                        source = iconAsset,
                        modifier = Modifier.size(s.dp(100f)),
                        contentScale = ContentScale.Fit
                    )
                }
                Spacer(modifier = Modifier.height(s.dp(24f)))
                Text(
                    text = console.name,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(74f),
                        letterSpacing = s.sp(-1f),
                        color = textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(s.dp(20f)))
                Box(
                    modifier = Modifier
                        .width(s.dp(420f))
                        .height(s.dp(12f))
                        .clip(RoundedCornerShape(s.dp(12f)))
                        .background(if (isLight) Color(0x1F101828) else Color(0x24FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(loaderBarProgress.value)
                            .clip(RoundedCornerShape(s.dp(12f)))
                            .background(Brush.horizontalGradient(listOf(console.s1, console.s2)))
                    )
                }
                Spacer(modifier = Modifier.height(s.dp(18f)))
                Text(
                    text = "CARGANDO EMULADOR…",
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = s.sp(24f),
                        letterSpacing = s.sp(4f),
                        color = textMuted
                    )
                )
            }
        }
    }
}

@Composable
private fun TopRowProgressBar(
    keyToken: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val progress = remember(keyToken) { Animatable(0f) }
    LaunchedEffect(keyToken) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(7000, easing = LinearEasing))
    }
    Box(modifier = modifier.background(Color(0x1AFFFFFF))) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.value)
                .background(color)
        )
    }
}

@Composable
private fun SectionHeaderRow(
    pillText: String,
    titleText: String,
    subtitleText: String,
    console: DashboardConsole,
    textPrimary: Color,
    scale: StageScale
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(scale.dp(18f))
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(scale.dp(14f)))
                .background(Brush.linearGradient(listOf(console.s1, console.s2)))
                .padding(horizontal = scale.dp(22f), vertical = scale.dp(4f))
        ) {
            Text(
                text = pillText,
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = scale.sp(44f),
                    letterSpacing = scale.sp(2f),
                    color = Color.White
                )
            )
        }
        Text(
            text = titleText,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = scale.sp(42f),
                letterSpacing = scale.sp(3f),
                color = textPrimary
            )
        )
        Text(
            text = subtitleText,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Normal,
                fontSize = scale.sp(27f),
                letterSpacing = scale.sp(1f),
                color = console.s2
            )
        )
    }
}

@Composable
private fun ConsolePosterCard(
    title: String,
    badgeLabel: String?,
    badgeValue: String,
    coverSource: String?,
    console: DashboardConsole,
    isLight: Boolean,
    scale: StageScale,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .shadow(scale.dp(14f), RoundedCornerShape(scale.dp(24f)), ambientColor = console.glow1)
            .clip(RoundedCornerShape(scale.dp(24f)))
            .background(Brush.linearGradient(listOf(console.s1, console.s2)))
            .border(scale.dp(4f), console.s2, RoundedCornerShape(scale.dp(24f)))
            .dashboardFocusable(
                accentColor = if (isLight) console.s1 else Color.White,
                cornerRadius = scale.dp(24f),
                focusScale = 1.05f,
                focusRequester = focusRequester,
                onFocused = onFocused,
                onClick = onClick
            )
    ) {
        // Fallback title behind cover image
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = scale.dp(14f), vertical = scale.dp(24f))
        ) {
            Text(
                text = title,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = scale.sp(24f),
                    color = Color.White
                )
            )
        }

        if (!coverSource.isNullOrBlank()) {
            DashboardImage(
                source = coverSource,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Bottom dark gradient scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Transparent,
                        1f to Color(0xE0000000)
                    )
                )
        )

        // Top right badge (.tpb)
        if (!badgeLabel.isNullOrBlank() && badgeValue.isNotBlank()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = scale.dp(12f))
                    .clip(RoundedCornerShape(bottomStart = scale.dp(12f), bottomEnd = scale.dp(12f)))
                    .background(Brush.verticalGradient(listOf(console.s1, console.s2)))
                    .padding(horizontal = scale.dp(12f), vertical = scale.dp(6f))
            ) {
                Text(
                    text = badgeLabel,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = scale.sp(14f),
                        letterSpacing = scale.sp(1.5f),
                        color = Color.White
                    )
                )
                Text(
                    text = badgeValue,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = scale.sp(24f),
                        color = Color.White
                    )
                )
            }
        }

        // Game title at bottom (.pt)
        val titleSize = when {
            title.length >= 50 -> scale.sp(15f)
            title.length >= 32 -> scale.sp(17f)
            else -> scale.sp(20f)
        }
        Text(
            text = title,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = titleSize,
                lineHeight = titleSize * 1.08f,
                color = Color.White,
                shadow = Shadow(Color.Black, Offset(0f, 2f), 6f)
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = scale.dp(10f), vertical = scale.dp(12f))
        )
    }
}
