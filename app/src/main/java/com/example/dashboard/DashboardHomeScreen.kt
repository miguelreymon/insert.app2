package com.example.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.SportsEsports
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.data.InputModeController
import com.example.data.SupabaseGamesRepository
import com.example.data.UserProfileManager
import com.example.model.DEFAULT_PROFILES
import com.example.ui.theme.DosisFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.min

@Composable
fun DashboardHomeScreen(
    themeConfig: DashboardThemeConfig,
    isExternalOverlayOpen: Boolean = false,
    externalFocusRestoreTick: Int = 0,
    onUpdateTheme: (DashboardThemeConfig) -> Unit,
    onOpenConsole: (String) -> Unit,
    onOpenConnectPads: () -> Unit,
    onOpenOnlineMatch: () -> Unit = {},
    onOpenChallenges: () -> Unit = {},
    onLaunchGame: (LaunchRequest) -> Unit,
    onBackToIntro: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val supabaseGames by SupabaseGamesRepository.gamesList.collectAsStateWithLifecycle()
    val isSupabaseLoading by SupabaseGamesRepository.isLoading.collectAsStateWithLifecycle()
    val isSupabaseConnected by SupabaseGamesRepository.isConnected.collectAsStateWithLifecycle()
    val currentProfile by UserProfileManager.currentProfile.collectAsStateWithLifecycle()
    val padServer = MainActivity.padServerInstance
    val connectedPlayers by padServer?.connectedPlayers?.collectAsStateWithLifecycle(emptySet())
        ?: remember { mutableStateOf(emptySet()) }
    val onlineMatchState by com.example.multiplayer.OnlineTurnMatchManager.state.collectAsStateWithLifecycle()

    val recents = remember(supabaseGames, currentProfile.pin) {
        RecentGamesManager.getDisplayRecents(context, supabaseGames)
    }

    var isDrawerOpen by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showInfoModal by remember { mutableStateOf<String?>(null) } // "premium" or "contacto"
    var retosTab by remember { mutableStateOf("global") } // "global" | "amigos"

    // Clock & greeting state updated every 5 seconds
    var clockText by remember { mutableStateOf("--:--") }
    var greetingText by remember { mutableStateOf("¡Hola!") }
    LaunchedEffect(Unit) {
        while (true) {
            val cal = Calendar.getInstance()
            val h = cal.get(Calendar.HOUR_OF_DAY)
            val m = cal.get(Calendar.MINUTE)
            clockText = String.format("%02d:%02d", h, m)
            greetingText = when {
                h < 6 -> "¡Buenas noches!"
                h < 13 -> "¡Buenos días!"
                h < 20 -> "¡Buenas tardes!"
                else -> "¡Buenas noches!"
            }
            delay(5000)
        }
    }

    // Auto-rotate Retos Global/Amigos every 7s
    LaunchedEffect(retosTab) {
        delay(7000)
        retosTab = if (retosTab == "global") "amigos" else "global"
    }

    // Entrance card animations & deterministic section FocusRequesters
    val leftCardAnim = remember { Animatable(0f) }
    val rightCardAnim = remember { Animatable(0f) }

    val homePillReq = remember { FocusRequester() }
    val accountPillReq = remember { FocusRequester() }
    val mandosPillReq = remember { FocusRequester() }
    val premiumPillReq = remember { FocusRequester() }
    val contactPillReq = remember { FocusRequester() }
    val cfgFocusRequester = remember { FocusRequester() }

    val drawerFirstFocusRequester = remember { FocusRequester() }
    val recentReqs = remember { List(3) { FocusRequester() } }
    val firstRecentFocusRequester = recentReqs[0]
    val libraryBtnReq = remember { FocusRequester() }
    val accountBtnFocusRequester = remember { FocusRequester() }
    val retosGlobalTabReq = remember { FocusRequester() }
    val retosAmigosTabReq = remember { FocusRequester() }
    val retosFooterBtnReq = remember { FocusRequester() }
    val retosOnline2PBtnReq = remember { FocusRequester() }

    val carouselPrevReq = remember { FocusRequester() }
    val carouselTileReqs = remember { List(CAROUSEL_CONSOLES.size) { FocusRequester() } }
    val firstCarouselFocusRequester = carouselTileReqs[0]
    val carouselNextReq = remember { FocusRequester() }

    var lastHomeFocusTarget by remember { mutableStateOf(firstRecentFocusRequester) }
    var lastLeftHeroFocusTarget by remember { mutableStateOf(firstRecentFocusRequester) }
    var lastHeroTarget by remember { mutableStateOf(accountBtnFocusRequester) }
    var lastCarouselIdx by remember { mutableIntStateOf(0) }
    var lastModalTriggerTarget by remember { mutableStateOf<FocusRequester?>(null) }
    var modalFocusRestorer by remember { mutableStateOf<(() -> Boolean)?>(null) }

    val hasHomeModal = isDrawerOpen || showAccountDialog || showInfoModal != null
    val hasAnyOverlay = hasHomeModal || isExternalOverlayOpen

    LaunchedEffect(Unit) {
        launch {
            delay(120)
            leftCardAnim.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
        }
        launch {
            delay(280)
            rightCardAnim.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
        }
        delay(220)
        val initialTarget = if (recents.isNotEmpty()) firstRecentFocusRequester else libraryBtnReq
        lastLeftHeroFocusTarget = initialTarget
        lastHeroTarget = initialTarget
        lastHomeFocusTarget = initialTarget
        runCatching { initialTarget.requestFocus() }
    }

    var hadDrawer by remember { mutableStateOf(false) }
    LaunchedEffect(isDrawerOpen) {
        if (isDrawerOpen) {
            delay(150)
            runCatching { drawerFirstFocusRequester.requestFocus() }
        } else if (hadDrawer) {
            delay(100)
            runCatching { cfgFocusRequester.requestFocus() }
        }
        hadDrawer = isDrawerOpen
    }

    var hadAccountOrInfoModal by remember { mutableStateOf(false) }
    LaunchedEffect(showAccountDialog, showInfoModal) {
        val openNow = showAccountDialog || showInfoModal != null
        if (hadAccountOrInfoModal && !openNow && !isExternalOverlayOpen) {
            delay(90)
            val target = lastModalTriggerTarget ?: lastHomeFocusTarget
            if (runCatching { target.requestFocus() }.isFailure) {
                runCatching { accountBtnFocusRequester.requestFocus() }
            }
        }
        hadAccountOrInfoModal = openNow
    }

    LaunchedEffect(externalFocusRestoreTick) {
        if (externalFocusRestoreTick > 0 && !hasHomeModal) {
            delay(90)
            val target = lastModalTriggerTarget ?: lastHomeFocusTarget
            if (runCatching { target.requestFocus() }.isFailure) {
                runCatching { mandosPillReq.requestFocus() }
            }
        }
    }

    DisposableEffect(isExternalOverlayOpen, isDrawerOpen, showAccountDialog, showInfoModal) {
        val restorer: () -> Boolean = {
            when {
                isDrawerOpen -> runCatching { drawerFirstFocusRequester.requestFocus() }.isSuccess
                showAccountDialog || showInfoModal != null -> modalFocusRestorer?.invoke() ?: false
                else -> runCatching { lastHomeFocusTarget.requestFocus() }.isSuccess ||
                    runCatching { accountBtnFocusRequester.requestFocus() }.isSuccess ||
                    runCatching { homePillReq.requestFocus() }.isSuccess
            }
        }
        if (!isExternalOverlayOpen) {
            InputModeController.currentFocusRestorer = restorer
        }
        onDispose {
            if (!isExternalOverlayOpen && InputModeController.currentFocusRestorer === restorer) {
                InputModeController.currentFocusRestorer = null
            }
        }
    }

    BackHandler(enabled = hasHomeModal) {
        when {
            isDrawerOpen -> isDrawerOpen = false
            showAccountDialog -> showAccountDialog = false
            showInfoModal != null -> showInfoModal = null
        }
    }

    val palette = themeConfig.palette
    val isLight = themeConfig.isLight
    val txColor = if (isLight) Color(0xFF1D1F26) else Color.White
    val mutColor = if (isLight) Color(0xFF5D6373) else Color(0xDBFFFFFF)
    val lineColor = if (isLight) Color(0x1F101828) else Color(0x2EFFFFFF)

    val rowListState = rememberLazyListState()

    fun leftHeroEntryTarget(): FocusRequester = if (recents.isNotEmpty()) lastLeftHeroFocusTarget else libraryBtnReq

    fun focusCarouselSection() {
        val visible = rowListState.layoutInfo.visibleItemsInfo
        val safeLastIdx = lastCarouselIdx.coerceIn(0, CAROUSEL_CONSOLES.lastIndex)
        val targetIdx = if (visible.any { it.index == safeLastIdx }) {
            safeLastIdx
        } else {
            rowListState.firstVisibleItemIndex.coerceIn(0, CAROUSEL_CONSOLES.lastIndex)
        }
        if (runCatching { carouselTileReqs[targetIdx].requestFocus() }.isFailure) {
            scope.launch {
                rowListState.animateScrollToItem(targetIdx)
                delay(50)
                runCatching { carouselTileReqs[targetIdx].requestFocus() }
            }
        }
    }

    fun launchSpeedrunChallenge() {
        val marioGame = findSupabaseGameMatch("Super Mario Bros", "nes", supabaseGames)
        val nesConsole = DashboardRepository.getConsoleByKey(context, "nes")
        onLaunchGame(
            LaunchRequest(
                title = marioGame?.title ?: "Super Mario Bros.",
                emulatorName = "Nintendo NES · Speedrun 1-1",
                consoleKey = "nes",
                iconAsset = DashboardRepository.getImgAsset(context, "nes"),
                c1 = nesConsole?.s1 ?: palette.a1,
                c2 = nesConsole?.s2 ?: palette.a2,
                coverSource = marioGame?.coverUrl ?: nesConsole?.topGames?.firstOrNull()?.coverAsset,
                sourceRectPx = null,
                supabaseGame = marioGame,
                isSpeedrun = true
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (isLight) Color(0xFFE9EDF3) else Color(0xFF0B0D12))
            .testTag("dashboard_home_screen")
    ) {
        val u = min(maxWidth.value / 1920f, maxHeight.value / 1080f)
        val s = remember(u) { StageScale(u) }

        CompositionLocalProvider(LocalDashboardFocusEnabled provides !hasAnyOverlay) {
            Box(modifier = Modifier.fillMaxSize()) {

        // 1. BACKGROUND IMAGE (.bg) + BRIGHTNESS + BLUR
        val brightnessMatrix = remember(themeConfig.brightness) {
            ColorMatrix().apply {
                setToScale(themeConfig.brightness, themeConfig.brightness, themeConfig.brightness, 1f)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = 1.03f; scaleY = 1.03f }
                .blur(1.5.dp)
        ) {
            DashboardImage(
                source = "img/fondo.png",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Brightness tint overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (themeConfig.brightness < 1f) {
                            Color.Black.copy(alpha = (1f - themeConfig.brightness).coerceIn(0f, 0.55f))
                        } else {
                            Color.White.copy(alpha = (themeConfig.brightness - 1f).coerceIn(0f, 0.25f))
                        }
                    )
            )
        }
        @Suppress("UNUSED_VARIABLE")
        val unused = brightnessMatrix

        // 2. SCRIM OVERLAY (.scrim)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isLight) {
                        Brush.verticalGradient(
                            0f to Color(0x55F0F3F8),
                            0.42f to Color(0x33F0F3F8),
                            1f to Color(0x7AF0F3F8)
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color(0x7A070C17),
                            0.4f to Color(0x55070C17),
                            1f to Color(0x9E050A13)
                        )
                    }
                )
        )

        // 3. TOP BAR (.top)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(s.dp(128f))
                .padding(start = s.dp(56f), end = s.dp(56f), top = s.dp(24f))
        ) {
            // Left Logo (decorative branding)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(s.dp(4f))
            ) {
                DashboardImage(
                    source = "img/logo.webp",
                    contentDescription = "Insert Coins",
                    modifier = Modifier.height(s.dp(54f)),
                    contentScale = ContentScale.Fit
                )
            }

            // Center Nav Pills (.nav)
            Row(
                horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.Center)
            ) {
                NavPillButton(
                    label = "Home",
                    iconSource = "img/homei.webp",
                    isSelected = true,
                    hasGreenDot = false,
                    palette = palette,
                    scale = s,
                    focusRequester = homePillReq,
                    onFocused = { lastHomeFocusTarget = homePillReq },
                    focusNavModifier = Modifier.focusProperties {
                        up = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = accountPillReq
                        down = leftHeroEntryTarget()
                    },
                    onClick = { /* Already Home */ }
                )
                NavPillButton(
                    label = "Mi cuenta",
                    iconSource = "img/av1.webp",
                    isSelected = false,
                    hasGreenDot = false,
                    palette = palette,
                    scale = s,
                    focusRequester = accountPillReq,
                    onFocused = { lastHomeFocusTarget = accountPillReq },
                    focusNavModifier = Modifier.focusProperties {
                        up = FocusRequester.Cancel
                        left = homePillReq
                        right = mandosPillReq
                        down = leftHeroEntryTarget()
                    },
                    onClick = {
                        lastModalTriggerTarget = accountPillReq
                        showAccountDialog = true
                    }
                )
                NavPillButton(
                    label = "Mandos",
                    iconSource = "res:mandos",
                    isSelected = false,
                    hasGreenDot = connectedPlayers.isNotEmpty(),
                    palette = palette,
                    scale = s,
                    focusRequester = mandosPillReq,
                    onFocused = { lastHomeFocusTarget = mandosPillReq },
                    focusNavModifier = Modifier.focusProperties {
                        up = FocusRequester.Cancel
                        left = accountPillReq
                        right = premiumPillReq
                        down = accountBtnFocusRequester
                    },
                    onClick = {
                        lastModalTriggerTarget = mandosPillReq
                        onOpenConnectPads()
                    }
                )
                NavPillButton(
                    label = "Premium",
                    iconSource = "res:premium",
                    isSelected = false,
                    hasGreenDot = false,
                    palette = palette,
                    scale = s,
                    focusRequester = premiumPillReq,
                    onFocused = { lastHomeFocusTarget = premiumPillReq },
                    focusNavModifier = Modifier.focusProperties {
                        up = FocusRequester.Cancel
                        left = mandosPillReq
                        right = contactPillReq
                        down = retosGlobalTabReq
                    },
                    onClick = {
                        lastModalTriggerTarget = premiumPillReq
                        showInfoModal = "premium"
                    }
                )
                NavPillButton(
                    label = "Contacto",
                    iconSource = "img/agenda.webp",
                    isSelected = false,
                    hasGreenDot = false,
                    palette = palette,
                    scale = s,
                    focusRequester = contactPillReq,
                    onFocused = { lastHomeFocusTarget = contactPillReq },
                    focusNavModifier = Modifier.focusProperties {
                        up = FocusRequester.Cancel
                        left = premiumPillReq
                        right = cfgFocusRequester
                        down = retosGlobalTabReq
                    },
                    onClick = {
                        lastModalTriggerTarget = contactPillReq
                        showInfoModal = "contacto"
                    }
                )
            }

            // Right Controls: Total Games Counter + Settings Gear Button (.gear #cfg)
            Row(
                horizontalArrangement = Arrangement.spacedBy(s.dp(14f)),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                TotalGamesCounterBadge(
                    totalGames = supabaseGames.size,
                    isLoading = isSupabaseLoading,
                    isConnected = isSupabaseConnected,
                    palette = palette,
                    scale = s
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(s.dp(80f))
                        .clip(CircleShape)
                        .background(Color(0x8C121C30))
                        .border(s.dp(2f), lineColor, CircleShape)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            left = contactPillReq
                            right = FocusRequester.Cancel
                            down = retosAmigosTabReq
                        }
                        .dashboardFocusable(
                            accentColor = palette.a1,
                            cornerRadius = s.dp(40f),
                            focusRequester = cfgFocusRequester,
                            onFocused = { lastHomeFocusTarget = cfgFocusRequester },
                            onClick = {
                                lastModalTriggerTarget = cfgFocusRequester
                                isDrawerOpen = true
                            }
                        )
                        .testTag("dashboard_btn_settings")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Ajustes",
                        tint = Color.White,
                        modifier = Modifier.size(s.dp(42f))
                    )
                }
            }
        }

        // 4. HERO 3-COLUMN GRID (.hero)
        Row(
            horizontalArrangement = Arrangement.spacedBy(s.dp(44f)),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = s.dp(150f),
                    bottom = s.dp(344f),
                    start = s.dp(72f),
                    end = s.dp(72f)
                )
        ) {
            // LEFT CARD: SEGUIR JUGANDO (.poke.seguir)
            val lProg = leftCardAnim.value
            Box(
                modifier = Modifier
                    .weight(0.86f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        alpha = lProg.coerceIn(0f, 1f)
                        translationX = -70f * (1f - lProg)
                        translationY = 40f * (1f - lProg)
                        rotationZ = -6f * (1f - lProg)
                        val sc = 0.9f + 0.1f * lProg
                        scaleX = sc
                        scaleY = sc
                    }
                    .clip(RoundedCornerShape(s.dp(36f)))
                    .background(Brush.linearGradient(listOf(Color(0xFFCBA876), Color(0xFFB38956))))
                    .border(s.dp(8f), Color(0xFF795535), RoundedCornerShape(s.dp(36f)))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header (.pr-head)
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = s.dp(18f), vertical = s.dp(14f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFFFFF7DF))
                                .border(s.dp(3f), Color(0xFF795535), CircleShape)
                                .padding(start = s.dp(8f), end = s.dp(20f), top = s.dp(5f), bottom = s.dp(5f))
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(s.dp(40f))
                                    .clip(CircleShape)
                                    .background(Brush.verticalGradient(listOf(Color(0xFF6F9A5C), Color(0xFF496341))))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(s.dp(24f))
                                )
                            }
                            Text(
                                text = "Seguir jugando",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(26f),
                                    color = Color(0xFF54452F)
                                )
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF496341))
                                .padding(horizontal = s.dp(16f), vertical = s.dp(5f))
                        ) {
                            Text(
                                text = "Recientes",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(20f),
                                    color = Color.White
                                )
                            )
                        }
                    }

                    // List (.sg-list)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = s.dp(14f))
                            .clip(RoundedCornerShape(s.dp(22f)))
                            .background(Color(0xFFFFF7DF))
                            .border(s.dp(4f), Color(0x30674B30), RoundedCornerShape(s.dp(22f)))
                            .padding(s.dp(12f))
                    ) {
                        val recentSlice = recents.take(3)
                        recentSlice.forEachIndexed { idx, rec ->
                            var rowBounds by remember { mutableStateOf<Rect?>(null) }
                            val cKey = mapSystemToDashboardKey(rec.system).ifBlank { "nes" }
                            val cons = DashboardRepository.getConsoleByKey(context, cKey)
                            val rowReq = recentReqs[idx]

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(12f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .onGloballyPositioned { rowBounds = it.boundsInWindow() }
                                    .clip(RoundedCornerShape(s.dp(20f)))
                                    .background(Color.White)
                                    .border(s.dp(3f), Color(0xFFE6D3A6), RoundedCornerShape(s.dp(20f)))
                                    .focusProperties {
                                        up = if (idx == 0) homePillReq else recentReqs[idx - 1]
                                        down = if (idx < recentSlice.lastIndex) recentReqs[idx + 1] else libraryBtnReq
                                        left = FocusRequester.Cancel
                                        right = accountBtnFocusRequester
                                    }
                                    .dashboardFocusable(
                                        accentColor = palette.a1,
                                        cornerRadius = s.dp(20f),
                                        focusScale = 1.025f,
                                        focusRequester = rowReq,
                                        onFocused = {
                                            lastLeftHeroFocusTarget = rowReq
                                            lastHeroTarget = rowReq
                                            lastHomeFocusTarget = rowReq
                                        },
                                        onClick = {
                                            val match = findSupabaseGameMatch(rec.title, cKey, supabaseGames)
                                            onLaunchGame(
                                                LaunchRequest(
                                                    title = match?.title ?: rec.title,
                                                    emulatorName = cons?.name ?: rec.system,
                                                    consoleKey = cKey,
                                                    iconAsset = DashboardRepository.getImgAsset(context, cons?.iconKey ?: cKey),
                                                    c1 = cons?.s1 ?: palette.a1,
                                                    c2 = cons?.s2 ?: palette.a2,
                                                    coverSource = match?.coverUrl ?: rec.coverUrlOrAsset.takeIf { it.isNotBlank() },
                                                    sourceRectPx = rowBounds,
                                                    supabaseGame = match
                                                )
                                            )
                                        }
                                    )
                                    .padding(start = s.dp(10f), end = s.dp(14f))
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(s.dp(82f))
                                        .clip(RoundedCornerShape(s.dp(16f)))
                                        .background(Color(0xFFEEEEEE))
                                        .border(s.dp(3f), Color(0xFF795535), RoundedCornerShape(s.dp(16f)))
                                ) {
                                    DashboardImage(
                                        source = rec.coverUrlOrAsset,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(s.dp(4f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = rec.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(23f),
                                            color = Color(0xFF54452F)
                                        )
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(s.dp(8f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color(0xFF496341))
                                                .padding(horizontal = s.dp(10f), vertical = s.dp(1f))
                                        ) {
                                            Text(
                                                text = rec.system.uppercase(),
                                                maxLines = 1,
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = s.sp(13f),
                                                    color = Color.White
                                                )
                                            )
                                        }
                                        Text(
                                            text = "${rec.whenLabel} · ${rec.timeLabel}",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                fontFamily = DosisFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = s.sp(16f),
                                                color = Color(0xFF796A51)
                                            )
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(s.dp(8f))
                                            .clip(CircleShape)
                                            .background(Color(0xFFEFE3C4))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth((rec.progressPct / 100f).coerceIn(0.1f, 1f))
                                                .clip(CircleShape)
                                                .background(Brush.horizontalGradient(listOf(Color(0xFF8FC46F), Color(0xFF496341))))
                                        )
                                    }
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(s.dp(if (idx == 0) 62f else 54f))
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(Color(0xFF6F9A5C), Color(0xFF496341))))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Jugar",
                                        tint = Color.White,
                                        modifier = Modifier.size(s.dp(28f))
                                    )
                                }
                            }
                        }
                    }

                    // Bottom button (.pr-btn)
                    Box(
                        modifier = Modifier.padding(horizontal = s.dp(18f), vertical = s.dp(14f))
                    ) {
                        val lastRecIdx = (recents.take(3).size - 1)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(s.dp(62f))
                                .shadow(s.dp(5f), CircleShape, ambientColor = Color(0xFF34492E))
                                .clip(CircleShape)
                                .background(Brush.verticalGradient(listOf(Color(0xFF6F9A5C), Color(0xFF496341))))
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                        focusCarouselSection()
                                        return@onPreviewKeyEvent true
                                    }
                                    false
                                }
                                .focusProperties {
                                    up = if (lastRecIdx >= 0) recentReqs[lastRecIdx] else homePillReq
                                    left = FocusRequester.Cancel
                                    right = accountBtnFocusRequester
                                }
                                .dashboardFocusable(
                                    accentColor = palette.a1,
                                    cornerRadius = s.dp(31f),
                                    focusRequester = libraryBtnReq,
                                    onFocused = {
                                        lastLeftHeroFocusTarget = libraryBtnReq
                                        lastHeroTarget = libraryBtnReq
                                        lastHomeFocusTarget = libraryBtnReq
                                    },
                                    onClick = {
                                        val firstSys = SupabaseGamesRepository.systemsList.value.firstOrNull()?.name
                                        val targetKey = firstSys?.let { mapSystemToDashboardKey(it) }?.ifBlank { null } ?: "nes"
                                        onOpenConsole(targetKey)
                                    }
                                )
                        ) {
                            Text(
                                text = "Ver mi biblioteca",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(26f),
                                    color = Color.White
                                )
                            )
                        }
                    }
                }
            }

            // CENTER COLUMN: GREETING / CLOCK / PROFILE (.me)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(
                        Brush.radialGradient(
                            colors = if (isLight) {
                                listOf(Color(0x8CFFFFFF), Color(0x47FFFFFF), Color.Transparent)
                            } else {
                                listOf(Color(0x85070D1A), Color(0x57070D1A), Color.Transparent)
                            }
                        )
                    )
            ) {
                Text(
                    text = clockText,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(102f),
                        lineHeight = s.sp(102f),
                        color = palette.a2,
                        fontFeatureSettings = "tnum",
                        shadow = Shadow(Color(0x4D000000), Offset(0f, 4f), 18f)
                    )
                )
                Spacer(modifier = Modifier.height(s.dp(4f)))
                Text(
                    text = greetingText,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = s.sp(26f),
                        color = mutColor
                    )
                )
                Text(
                    text = "Te damos la bienvenida",
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(54f),
                        lineHeight = s.sp(58f),
                        color = txColor,
                        shadow = Shadow(Color(0x40000000), Offset(0f, 2f), 14f)
                    )
                )

                Spacer(modifier = Modifier.height(s.dp(14f)))

                // Avatar (.mav)
                val matchedUniverse = DASHBOARD_UNIVERSES.firstOrNull {
                    it.name.equals(themeConfig.universeName, ignoreCase = true)
                }
                val avatarAsset = matchedUniverse?.let { "i2/a_${it.avatarKey}.webp" } ?: "img/av1.webp"

                Box(
                    modifier = Modifier
                        .size(s.dp(170f))
                        .shadow(s.dp(16f), CircleShape)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.a1, palette.a2)))
                        .padding(s.dp(7f))
                ) {
                    DashboardImage(
                        source = avatarAsset,
                        contentDescription = currentProfile.username,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }

                Spacer(modifier = Modifier.height(s.dp(6f)))
                Text(
                    text = currentProfile.username,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = s.sp(38f),
                        color = txColor
                    )
                )
                Text(
                    text = "${currentProfile.title} · Nivel ${currentProfile.level}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = s.sp(22f),
                        color = mutColor
                    )
                )

                Spacer(modifier = Modifier.height(s.dp(12f)))

                // CTA Pill (.btn)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(s.dp(66f))
                        .shadow(s.dp(10f), CircleShape)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.a1, palette.a2)))
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                focusCarouselSection()
                                return@onPreviewKeyEvent true
                            }
                            false
                        }
                        .focusProperties {
                            up = mandosPillReq
                            left = leftHeroEntryTarget()
                            right = retosFooterBtnReq
                        }
                        .dashboardFocusable(
                            accentColor = palette.a1,
                            cornerRadius = s.dp(33f),
                            focusRequester = accountBtnFocusRequester,
                            onFocused = {
                                lastHeroTarget = accountBtnFocusRequester
                                lastHomeFocusTarget = accountBtnFocusRequester
                            },
                            onClick = {
                                lastModalTriggerTarget = accountBtnFocusRequester
                                showAccountDialog = true
                            }
                        )
                        .padding(horizontal = s.dp(36f))
                ) {
                    Text(
                        text = "Cambiar Cuenta o PIN",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(24f),
                            color = Color.White
                        )
                    )
                }
            }

            // RIGHT CARD: RETOS (.plaza.retos)
            val rProg = rightCardAnim.value
            Box(
                modifier = Modifier
                    .weight(0.86f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        alpha = rProg.coerceIn(0f, 1f)
                        translationX = 70f * (1f - rProg)
                        translationY = 40f * (1f - rProg)
                        rotationZ = 6f * (1f - rProg)
                        val sc = 0.9f + 0.1f * rProg
                        scaleX = sc
                        scaleY = sc
                    }
                    .shadow(s.dp(12f), RoundedCornerShape(s.dp(34f)), ambientColor = Color(0xFFD4540A))
                    .clip(RoundedCornerShape(s.dp(34f)))
                    .background(Color(0xFFFFFAF1))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header (.pz-top)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color(0xFFFFB61E), Color(0xFFFF7A1A))))
                            .padding(horizontal = s.dp(20f), vertical = s.dp(14f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.28f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = s.dp(110f))
                                .size(s.dp(34f))
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(s.dp(44f))
                                    .clip(RoundedCornerShape(s.dp(12f)))
                                    .background(Color.White.copy(alpha = 0.24f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(s.dp(28f))
                                )
                            }
                            Text(
                                text = "Retos",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(31f),
                                    color = Color.White
                                )
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x33000000))
                                    .padding(horizontal = s.dp(14f), vertical = s.dp(4f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(s.dp(12f))
                                        .clip(CircleShape)
                                        .background(Color(0xFFFFF3B0))
                                )
                                Text(
                                    text = "7 activos",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(20f),
                                        color = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // Stage (.rt-stage)
                    val activeRows = if (retosTab == "global") GLOBAL_CHALLENGES else FRIENDS_CHALLENGES
                    val myRankLabel = if (retosTab == "global") "Tu puesto" else "Entre amigos"
                    val myRankNum = if (retosTab == "global") "#12" else "#2"

                    Column(
                        verticalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFFFF0D8))))
                            .padding(horizontal = s.dp(16f), vertical = s.dp(12f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf("global" to "Global", "amigos" to "Amigos").forEach { (key, label) ->
                                val isOn = retosTab == key
                                val tabReq = if (key == "global") retosGlobalTabReq else retosAmigosTabReq
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (isOn) Brush.verticalGradient(listOf(Color(0xFFFFB61E), Color(0xFFFF7A1A)))
                                            else Brush.verticalGradient(listOf(Color(0xFFFFE8C7), Color(0xFFFFE8C7)))
                                        )
                                        .border(
                                            s.dp(2f),
                                            if (isOn) Color.Transparent else Color(0xFFFFD9A6),
                                            CircleShape
                                        )
                                        .focusProperties {
                                            up = if (key == "global") premiumPillReq else cfgFocusRequester
                                            down = retosFooterBtnReq
                                            left = if (key == "global") accountBtnFocusRequester else retosGlobalTabReq
                                            right = if (key == "global") retosAmigosTabReq else FocusRequester.Cancel
                                        }
                                        .dashboardFocusable(
                                            accentColor = palette.a1,
                                            cornerRadius = s.dp(20f),
                                            focusScale = 1.05f,
                                            focusRequester = tabReq,
                                            onFocused = {
                                                lastHeroTarget = tabReq
                                                lastHomeFocusTarget = tabReq
                                            },
                                            onClick = { retosTab = key }
                                        )
                                        .padding(horizontal = s.dp(16f), vertical = s.dp(5f))
                                ) {
                                    Text(
                                        text = label,
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(19f),
                                            color = if (isOn) Color.White else Color(0xFFA8530C)
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(7f))
                            ) {
                                Text(
                                    text = myRankLabel,
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = s.sp(18f),
                                        color = Color(0xFFA8530C)
                                    )
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFF4A2608))
                                        .padding(horizontal = s.dp(12f), vertical = s.dp(2f))
                                ) {
                                    Text(
                                        text = myRankNum,
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(19f),
                                            color = Color(0xFFFFD24A)
                                        )
                                    )
                                }
                            }
                        }

                        activeRows.forEach { row ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(s.dp(14f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(s.dp(20f)))
                                    .background(Color.White)
                                    .border(s.dp(2f), Color(0xFFFFD9A6), RoundedCornerShape(s.dp(20f)))
                                    .padding(start = s.dp(12f), end = s.dp(16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(s.dp(66f))
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .border(s.dp(4f), row.color, CircleShape)
                                ) {
                                    DashboardImage(
                                        source = "i2/a_${row.imgKey}.webp",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(23f),
                                            color = Color(0xFF4A2608)
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(s.dp(4f)))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(s.dp(8f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(row.color)
                                                .padding(horizontal = s.dp(10f), vertical = s.dp(1f))
                                        ) {
                                            Text(
                                                text = row.kind.uppercase(),
                                                style = TextStyle(
                                                    fontFamily = DosisFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = s.sp(13f),
                                                    color = Color.White
                                                )
                                            )
                                        }
                                        Text(
                                            text = row.meta,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                fontFamily = DosisFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = s.sp(17f),
                                                color = Color(0xFF8A5A2A)
                                            )
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = row.big,
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = s.sp(25f),
                                            color = Color(0xFFD4540A)
                                        )
                                    )
                                    Text(
                                        text = row.small,
                                        style = TextStyle(
                                            fontFamily = DosisFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = s.sp(15f),
                                            color = Color(0xFF8A5A2A)
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Footer (.pz-foot)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(s.dp(10f)),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFFFFAF1))
                            .padding(horizontal = s.dp(20f), vertical = s.dp(14f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(8f)),
                            modifier = Modifier
                                .weight(1.05f)
                                .height(s.dp(62f))
                                .shadow(s.dp(5f), CircleShape, ambientColor = Color(0xFFD4540A))
                                .clip(CircleShape)
                                .background(Brush.verticalGradient(listOf(Color(0xFFFFB61E), Color(0xFFFF7A1A))))
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                        focusCarouselSection()
                                        return@onPreviewKeyEvent true
                                    }
                                    false
                                }
                                .focusProperties {
                                    up = if (retosTab == "amigos") retosAmigosTabReq else retosGlobalTabReq
                                    left = accountBtnFocusRequester
                                    right = retosOnline2PBtnReq
                                }
                                .dashboardFocusable(
                                    accentColor = palette.a1,
                                    cornerRadius = s.dp(31f),
                                    focusRequester = retosFooterBtnReq,
                                    onFocused = {
                                        lastHeroTarget = retosFooterBtnReq
                                        lastHomeFocusTarget = retosFooterBtnReq
                                    },
                                    onClick = {
                                        lastModalTriggerTarget = retosFooterBtnReq
                                        onOpenChallenges()
                                    }
                                )
                                .padding(horizontal = s.dp(14f))
                                .testTag("dashboard_btn_speedrun_retos")
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(s.dp(24f))
                            )
                            Text(
                                text = "RETOS",
                                maxLines = 1,
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(22f),
                                    letterSpacing = s.sp(0.4f),
                                    color = Color.White
                                )
                            )
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(s.dp(62f))
                                .shadow(s.dp(5f), CircleShape, ambientColor = Color(0xFF15803D))
                                .clip(CircleShape)
                                .background(
                                    if (onlineMatchState.isInMatch) {
                                        Brush.verticalGradient(listOf(Color(0xFF22C55E), Color(0xFF15803D)))
                                    } else {
                                        Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFDC2626)))
                                    }
                                )
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                        focusCarouselSection()
                                        return@onPreviewKeyEvent true
                                    }
                                    false
                                }
                                .focusProperties {
                                    up = retosAmigosTabReq
                                    left = retosFooterBtnReq
                                    right = FocusRequester.Cancel
                                }
                                .dashboardFocusable(
                                    accentColor = palette.a1,
                                    cornerRadius = s.dp(31f),
                                    focusRequester = retosOnline2PBtnReq,
                                    onFocused = {
                                        lastHeroTarget = retosOnline2PBtnReq
                                        lastHomeFocusTarget = retosOnline2PBtnReq
                                    },
                                    onClick = {
                                        lastModalTriggerTarget = retosOnline2PBtnReq
                                        onOpenOnlineMatch()
                                    }
                                )
                                .padding(horizontal = s.dp(12f))
                                .testTag("dashboard_btn_online_2_houses")
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .size(s.dp(10f))
                                    .clip(CircleShape)
                                    .background(if (onlineMatchState.isInMatch) Color(0xFF86EFAC) else Color(0xFFFACC15))
                            )
                            Text(
                                text = if (onlineMatchState.isInMatch) onlineMatchState.matchCode else "2 CASAS",
                                maxLines = 1,
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = s.sp(21f),
                                    letterSpacing = s.sp(0.4f),
                                    color = Color.White
                                )
                            )
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 5. BOTTOM CONSOLES CAROUSEL (.cons)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(s.dp(6f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = s.dp(40f), end = s.dp(40f), bottom = s.dp(46f))
        ) {
            // Left arrow (#pv)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = s.dp(64f), height = s.dp(100f))
                    .clip(RoundedCornerShape(s.dp(20f)))
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown) {
                            when (ev.key) {
                                Key.DirectionRight -> {
                                    val firstVis = rowListState.firstVisibleItemIndex.coerceIn(0, CAROUSEL_CONSOLES.lastIndex)
                                    runCatching { carouselTileReqs[firstVis].requestFocus() }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionUp -> {
                                    runCatching { libraryBtnReq.requestFocus() }
                                    return@onPreviewKeyEvent true
                                }
                                else -> Unit
                            }
                        }
                        false
                    }
                    .focusProperties {
                        left = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                        up = libraryBtnReq
                    }
                    .dashboardFocusable(
                        accentColor = palette.a1,
                        cornerRadius = s.dp(20f),
                        focusRequester = carouselPrevReq,
                        onFocused = { lastHomeFocusTarget = carouselPrevReq },
                        onClick = {
                            scope.launch {
                                val target = (rowListState.firstVisibleItemIndex - 3).coerceAtLeast(0)
                                rowListState.animateScrollToItem(target)
                            }
                        }
                    )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Anterior",
                    tint = txColor,
                    modifier = Modifier.size(s.dp(44f))
                )
            }

            LazyRow(
                state = rowListState,
                horizontalArrangement = Arrangement.spacedBy(s.dp(18f)),
                contentPadding = PaddingValues(horizontal = s.dp(14f), vertical = s.dp(20f)),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(CAROUSEL_CONSOLES, key = { _, item -> item.consoleKey }) { idx, entry ->
                    ConsoleCarouselTile(
                        entry = entry,
                        palette = palette,
                        scale = s,
                        focusRequester = carouselTileReqs[idx],
                        tileModifier = Modifier
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown) {
                                    when (ev.key) {
                                        Key.DirectionRight -> {
                                            if (idx < CAROUSEL_CONSOLES.lastIndex) {
                                                val nextIdx = idx + 1
                                                scope.launch {
                                                    val visible = rowListState.layoutInfo.visibleItemsInfo
                                                    val nextFullyVisible = visible.any { it.index == nextIdx && it.offset + it.size <= rowListState.layoutInfo.viewportEndOffset }
                                                    if (!nextFullyVisible) {
                                                        rowListState.animateScrollToItem((nextIdx - 2).coerceAtLeast(0))
                                                    }
                                                    delay(25)
                                                    runCatching { carouselTileReqs[nextIdx].requestFocus() }
                                                }
                                            } else {
                                                runCatching { carouselNextReq.requestFocus() }
                                            }
                                            return@onPreviewKeyEvent true
                                        }
                                        Key.DirectionLeft -> {
                                            if (idx > 0) {
                                                val prevIdx = idx - 1
                                                scope.launch {
                                                    val visible = rowListState.layoutInfo.visibleItemsInfo
                                                    val prevFullyVisible = visible.any { it.index == prevIdx && it.offset >= rowListState.layoutInfo.viewportStartOffset }
                                                    if (!prevFullyVisible) {
                                                        rowListState.animateScrollToItem(prevIdx)
                                                    }
                                                    delay(25)
                                                    runCatching { carouselTileReqs[prevIdx].requestFocus() }
                                                }
                                            } else {
                                                runCatching { carouselPrevReq.requestFocus() }
                                            }
                                            return@onPreviewKeyEvent true
                                        }
                                        Key.DirectionUp -> {
                                            if (runCatching { lastHeroTarget.requestFocus() }.isFailure) {
                                                runCatching { accountBtnFocusRequester.requestFocus() }
                                            }
                                            return@onPreviewKeyEvent true
                                        }
                                        Key.DirectionDown -> return@onPreviewKeyEvent true
                                        else -> Unit
                                    }
                                }
                                false
                            }
                            .focusProperties {
                                down = FocusRequester.Cancel
                            },
                        onFocused = {
                            lastCarouselIdx = idx
                            lastHomeFocusTarget = carouselTileReqs[idx]
                            scope.launch {
                                val visible = rowListState.layoutInfo.visibleItemsInfo
                                val isFullyVisible = visible.any {
                                    it.index == idx &&
                                        it.offset >= rowListState.layoutInfo.viewportStartOffset &&
                                        it.offset + it.size <= rowListState.layoutInfo.viewportEndOffset
                                }
                                if (!isFullyVisible) {
                                    rowListState.animateScrollToItem((idx - 1).coerceAtLeast(0))
                                }
                            }
                        },
                        onClick = { onOpenConsole(entry.consoleKey) }
                    )
                }
            }

            // Right arrow (#nx)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = s.dp(64f), height = s.dp(100f))
                    .clip(RoundedCornerShape(s.dp(20f)))
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown) {
                            when (ev.key) {
                                Key.DirectionLeft -> {
                                    val lastVisIdx = rowListState.layoutInfo.visibleItemsInfo
                                        .lastOrNull()?.index?.coerceIn(0, CAROUSEL_CONSOLES.lastIndex)
                                        ?: CAROUSEL_CONSOLES.lastIndex
                                    runCatching { carouselTileReqs[lastVisIdx].requestFocus() }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionUp -> {
                                    runCatching { retosFooterBtnReq.requestFocus() }
                                    return@onPreviewKeyEvent true
                                }
                                else -> Unit
                            }
                        }
                        false
                    }
                    .focusProperties {
                        right = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                        up = retosFooterBtnReq
                    }
                    .dashboardFocusable(
                        accentColor = palette.a1,
                        cornerRadius = s.dp(20f),
                        focusRequester = carouselNextReq,
                        onFocused = { lastHomeFocusTarget = carouselNextReq },
                        onClick = {
                            scope.launch {
                                val target = (rowListState.firstVisibleItemIndex + 3)
                                    .coerceAtMost(CAROUSEL_CONSOLES.lastIndex)
                                rowListState.animateScrollToItem(target)
                            }
                        }
                    )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Siguiente",
                    tint = txColor,
                    modifier = Modifier.size(s.dp(44f))
                )
            }
        }

        // 6. BOTTOM HINT (.hint)
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = s.dp(12f))
        ) {
            HintChip("◀ ▲ ▼ ▶", "Mover", mutColor, s)
            Spacer(modifier = Modifier.width(s.dp(16f)))
            HintChip("A", "Seleccionar", mutColor, s)
            Spacer(modifier = Modifier.width(s.dp(16f)))
            HintChip("B", "Atrás", mutColor, s)
        }
            } // end Home background layer Box
        } // end CompositionLocalProvider

        // 7. RIGHT PERSONALIZATION DRAWER (.drawer)
        AnimatedVisibility(
            visible = isDrawerOpen,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(250))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { isDrawerOpen = false }
                    )
            )
        }

        AnimatedVisibility(
            visible = isDrawerOpen,
            enter = slideInHorizontally(tween(350)) { it },
            exit = slideOutHorizontally(tween(300)) { it },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            CompositionLocalProvider(LocalDashboardFocusEnabled provides !isExternalOverlayOpen) {
                val drawerClaroReq = remember { FocusRequester() }
                val paletteReqs = remember { List(DASHBOARD_PALETTES.size) { FocusRequester() } }
                val drawerBrilloMasReq = remember { FocusRequester() }
                val drawerBrilloMenosReq = remember { FocusRequester() }
                val drawerCamOnReq = remember { FocusRequester() }
                val drawerCamOffReq = remember { FocusRequester() }
                val drawerCloseReq = remember { FocusRequester() }

                Column(
                    verticalArrangement = Arrangement.spacedBy(s.dp(20f)),
                    modifier = Modifier
                        .width(s.dp(640f))
                        .fillMaxHeight()
                        .background(Color(0xF7101622))
                        .border(s.dp(2f), lineColor, RoundedCornerShape(0.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(s.dp(42f))
                        .clickable(enabled = false) {}
                ) {
                    Text(
                        text = "Personaliza tu Home",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = s.sp(44f),
                            color = Color.White
                        )
                    )

                    // Tema Oscuro / Claro
                    Column(verticalArrangement = Arrangement.spacedBy(s.dp(10f))) {
                        Text(
                            text = "Tema",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = s.sp(22f),
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(s.dp(12f))) {
                            DrawerOptionPill(
                                label = "Oscuro",
                                selected = !themeConfig.isLight,
                                palette = palette,
                                scale = s,
                                focusRequester = drawerFirstFocusRequester,
                                pillModifier = Modifier.focusProperties {
                                    up = FocusRequester.Cancel
                                    left = FocusRequester.Cancel
                                    right = drawerClaroReq
                                    down = paletteReqs[0]
                                },
                                onClick = { onUpdateTheme(themeConfig.copy(isLight = false)) }
                            )
                            DrawerOptionPill(
                                label = "Claro",
                                selected = themeConfig.isLight,
                                palette = palette,
                                scale = s,
                                focusRequester = drawerClaroReq,
                                pillModifier = Modifier.focusProperties {
                                    up = FocusRequester.Cancel
                                    left = drawerFirstFocusRequester
                                    right = FocusRequester.Cancel
                                    down = paletteReqs[1.coerceAtMost(paletteReqs.lastIndex)]
                                },
                                onClick = { onUpdateTheme(themeConfig.copy(isLight = true)) }
                            )
                        }
                    }

                    // Color del Home (4 swatches)
                    Column(verticalArrangement = Arrangement.spacedBy(s.dp(10f))) {
                        Text(
                            text = "Color del Home",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = s.sp(22f),
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(s.dp(14f))) {
                            DASHBOARD_PALETTES.forEachIndexed { pIdx, pal ->
                                val isSel = pal.id == themeConfig.accentIndex
                                Box(
                                    modifier = Modifier
                                        .size(s.dp(64f))
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(pal.a1, pal.a2)))
                                        .border(
                                            width = if (isSel) s.dp(4f) else s.dp(3f),
                                            color = if (isSel) Color.White else Color.White.copy(alpha = 0.75f),
                                            shape = CircleShape
                                        )
                                        .focusProperties {
                                            up = if (pIdx == 0) drawerFirstFocusRequester else drawerClaroReq
                                            down = if (pIdx <= 1) drawerBrilloMasReq else drawerBrilloMenosReq
                                            left = if (pIdx > 0) paletteReqs[pIdx - 1] else FocusRequester.Cancel
                                            right = if (pIdx < DASHBOARD_PALETTES.lastIndex) paletteReqs[pIdx + 1] else FocusRequester.Cancel
                                        }
                                        .dashboardFocusable(
                                            accentColor = pal.a1,
                                            cornerRadius = s.dp(32f),
                                            focusRequester = paletteReqs[pIdx],
                                            onClick = { onUpdateTheme(themeConfig.copy(accentIndex = pal.id)) }
                                        )
                                )
                            }
                        }
                    }

                    // Brillo
                    Column(verticalArrangement = Arrangement.spacedBy(s.dp(10f))) {
                        Text(
                            text = "Efectos",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = s.sp(22f),
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(s.dp(12f))) {
                            DrawerOptionPill(
                                label = "Brillo +",
                                selected = false,
                                palette = palette,
                                scale = s,
                                focusRequester = drawerBrilloMasReq,
                                pillModifier = Modifier.focusProperties {
                                    up = paletteReqs[0]
                                    left = FocusRequester.Cancel
                                    right = drawerBrilloMenosReq
                                    down = drawerCamOnReq
                                },
                                onClick = {
                                    onUpdateTheme(themeConfig.copy(brightness = (themeConfig.brightness + 0.1f).coerceAtMost(1.2f)))
                                }
                            )
                            DrawerOptionPill(
                                label = "Brillo −",
                                selected = false,
                                palette = palette,
                                scale = s,
                                focusRequester = drawerBrilloMenosReq,
                                pillModifier = Modifier.focusProperties {
                                    up = paletteReqs[1.coerceAtMost(paletteReqs.lastIndex)]
                                    left = drawerBrilloMasReq
                                    right = FocusRequester.Cancel
                                    down = drawerCamOffReq
                                },
                                onClick = {
                                    onUpdateTheme(themeConfig.copy(brightness = (themeConfig.brightness - 0.1f).coerceAtLeast(0.4f)))
                                }
                            )
                        }
                    }

                    // Cámara en vivo durante partida
                    Column(verticalArrangement = Arrangement.spacedBy(s.dp(8f))) {
                        Text(
                            text = "Cámara en partida",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = s.sp(22f),
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(s.dp(12f))) {
                            DrawerOptionPill(
                                label = "Activada",
                                selected = themeConfig.cameraEnabled,
                                palette = palette,
                                scale = s,
                                focusRequester = drawerCamOnReq,
                                pillModifier = Modifier
                                    .focusProperties {
                                        up = drawerBrilloMasReq
                                        left = FocusRequester.Cancel
                                        right = drawerCamOffReq
                                        down = drawerCloseReq
                                    }
                                    .testTag("drawer_camera_on"),
                                onClick = { onUpdateTheme(themeConfig.copy(cameraEnabled = true)) }
                            )
                            DrawerOptionPill(
                                label = "Desactivada",
                                selected = !themeConfig.cameraEnabled,
                                palette = palette,
                                scale = s,
                                focusRequester = drawerCamOffReq,
                                pillModifier = Modifier
                                    .focusProperties {
                                        up = drawerBrilloMenosReq
                                        left = drawerCamOnReq
                                        right = FocusRequester.Cancel
                                        down = drawerCloseReq
                                    }
                                    .testTag("drawer_camera_off"),
                                onClick = { onUpdateTheme(themeConfig.copy(cameraEnabled = false)) }
                            )
                        }
                        Text(
                            text = "Activa la cámara frontal del mando móvil (HTTPS) en un círculo lateral al jugar.",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = s.sp(17f),
                                color = Color.White.copy(alpha = 0.56f)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(s.dp(8f)))

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(s.dp(68f))
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(palette.a1, palette.a2)))
                            .focusProperties {
                                up = drawerCamOnReq
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            }
                            .dashboardFocusable(
                                accentColor = palette.a1,
                                cornerRadius = s.dp(34f),
                                focusRequester = drawerCloseReq,
                                onClick = { isDrawerOpen = false }
                            )
                    ) {
                        Text(
                            text = "Cerrar",
                            style = TextStyle(
                                fontFamily = DosisFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = s.sp(25f),
                                color = Color.White
                            )
                        )
                    }
                }
            }
        }

        // 8. ACCOUNT / PROFILE SWITCHER MODAL
        if (showAccountDialog) {
            CompositionLocalProvider(LocalDashboardFocusEnabled provides !isExternalOverlayOpen) {
                AccountSwitcherDialog(
                    currentPin = currentProfile.pin,
                    palette = palette,
                    scale = s,
                    onRegisterFocusRestorer = { modalFocusRestorer = it },
                    onSelectPin = { pin ->
                        UserProfileManager.loginWithPin(context, pin)
                        showAccountDialog = false
                    },
                    onGoToKeypad = {
                        showAccountDialog = false
                        onBackToIntro()
                    },
                    onDismiss = { showAccountDialog = false }
                )
            }
        }

        // 9. INFO MODAL (Premium / Contacto)
        if (showInfoModal != null) {
            CompositionLocalProvider(LocalDashboardFocusEnabled provides !isExternalOverlayOpen) {
                DashboardInfoModal(
                    kind = showInfoModal!!,
                    palette = palette,
                    scale = s,
                    onRegisterFocusRestorer = { modalFocusRestorer = it },
                    onDismiss = { showInfoModal = null }
                )
            }
        }
    }
}

@Composable
private fun NavPillButton(
    label: String,
    iconSource: String,
    isSelected: Boolean,
    hasGreenDot: Boolean,
    palette: DashboardAccentPalette,
    scale: StageScale,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    focusNavModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgBrush = if (isSelected) {
        Brush.linearGradient(listOf(palette.a1, palette.a2))
    } else {
        Brush.verticalGradient(listOf(Color.White, Color(0xFFD8E4F7)))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(scale.dp(10f)),
        modifier = Modifier
            .height(scale.dp(62f))
            .shadow(scale.dp(6f), CircleShape)
            .clip(CircleShape)
            .background(bgBrush)
            .then(focusNavModifier)
            .dashboardFocusable(
                accentColor = palette.a1,
                cornerRadius = scale.dp(31f),
                focusRequester = focusRequester,
                onFocused = onFocused,
                onClick = onClick
            )
            .padding(start = scale.dp(10f), end = scale.dp(18f))
    ) {
        DashboardImage(
            source = iconSource,
            contentDescription = label,
            modifier = Modifier
                .size(scale.dp(40f))
                .clip(RoundedCornerShape(scale.dp(12f))),
            contentScale = ContentScale.Fit
        )
        Text(
            text = label.uppercase(),
            maxLines = 1,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = scale.sp(19f),
                letterSpacing = scale.sp(0.3f),
                color = if (isSelected) Color.White else Color(0xFF0A1B2B)
            )
        )
        if (hasGreenDot) {
            Box(
                modifier = Modifier
                    .size(scale.dp(12f))
                    .clip(CircleShape)
                    .background(Color(0xFF3FE06A))
            )
        }
    }
}

@Composable
private fun TotalGamesCounterBadge(
    totalGames: Int,
    isLoading: Boolean,
    isConnected: Boolean?,
    palette: DashboardAccentPalette,
    scale: StageScale
) {
    val animatedCount by animateIntAsState(
        targetValue = totalGames,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "total_games_count"
    )
    val countText = if (isLoading && totalGames == 0) "…" else animatedCount.toString()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(scale.dp(10f)),
        modifier = Modifier
            .height(scale.dp(62f))
            .shadow(scale.dp(6f), CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD8E4F7))))
            .border(
                width = scale.dp(1.5f),
                color = palette.a1.copy(alpha = 0.42f),
                shape = CircleShape
            )
            .padding(start = scale.dp(10f), end = scale.dp(18f))
            .testTag("dashboard_total_games_counter")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(scale.dp(42f))
                .clip(RoundedCornerShape(scale.dp(13f)))
                .background(Brush.linearGradient(listOf(palette.a1, palette.a2)))
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = "Total de juegos",
                tint = Color.White,
                modifier = Modifier.size(scale.dp(24f))
            )
        }

        Text(
            text = countText,
            maxLines = 1,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = scale.sp(22f),
                fontFeatureSettings = "tnum",
                color = Color(0xFF0A1B2B)
            )
        )

        Text(
            text = if (totalGames == 1) "JUEGO" else "JUEGOS",
            maxLines = 1,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = scale.sp(16f),
                letterSpacing = scale.sp(0.5f),
                color = Color(0xFF475569)
            )
        )

        if (isConnected == true || isLoading) {
            Box(
                modifier = Modifier
                    .size(scale.dp(10f))
                    .clip(CircleShape)
                    .background(if (isConnected == true) Color(0xFF3FE06A) else Color(0xFFFFC928))
            )
        }
    }
}

@Composable
private fun ConsoleCarouselTile(
    entry: CarouselConsoleEntry,
    palette: DashboardAccentPalette,
    scale: StageScale,
    focusRequester: FocusRequester? = null,
    tileModifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .size(scale.dp(176f))
            .shadow(scale.dp(8f), RoundedCornerShape(scale.dp(28f)))
            .clip(RoundedCornerShape(scale.dp(28f)))
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD2DCE7))))
            .then(tileModifier)
            .dashboardFocusable(
                accentColor = palette.a1,
                cornerRadius = scale.dp(28f),
                focusRequester = focusRequester,
                onFocused = onFocused,
                onClick = onClick
            )
            .padding(horizontal = scale.dp(10f), vertical = scale.dp(8f))
            .testTag("console_tile_${entry.consoleKey}")
    ) {
        DashboardImage(
            source = "img/${entry.iconKey}.webp",
            contentDescription = entry.label,
            modifier = Modifier.size(scale.dp(98f)),
            contentScale = ContentScale.Fit
        )
        Spacer(modifier = Modifier.height(scale.dp(6f)))
        Text(
            text = entry.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = scale.sp(20f),
                color = Color(0xFF0A1B2B)
            )
        )
    }
}

@Composable
private fun HintChip(keyText: String, label: String, mutColor: Color, scale: StageScale) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(scale.dp(6f))) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.9f))
                .padding(horizontal = scale.dp(10f), vertical = scale.dp(2f))
        ) {
            Text(
                text = keyText,
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = scale.sp(17f),
                    color = Color(0xFF0A1B2B)
                )
            )
        }
        Text(
            text = label,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = scale.sp(19f),
                color = mutColor
            )
        )
    }
}

@Composable
private fun DrawerOptionPill(
    label: String,
    selected: Boolean,
    palette: DashboardAccentPalette,
    scale: StageScale,
    focusRequester: FocusRequester? = null,
    pillModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(scale.dp(64f))
            .clip(CircleShape)
            .background(
                if (selected) Brush.linearGradient(listOf(palette.a1, palette.a2))
                else Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x1FFFFFFF)))
            )
            .border(
                scale.dp(2f),
                if (selected) Color.Transparent else Color(0x2EFFFFFF),
                CircleShape
            )
            .then(pillModifier)
            .dashboardFocusable(
                accentColor = palette.a1,
                cornerRadius = scale.dp(32f),
                focusRequester = focusRequester,
                onClick = onClick
            )
            .padding(horizontal = scale.dp(28f))
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = DosisFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = scale.sp(24f),
                color = Color.White
            )
        )
    }
}

@Composable
private fun AccountSwitcherDialog(
    currentPin: String,
    palette: DashboardAccentPalette,
    scale: StageScale,
    onRegisterFocusRestorer: ((() -> Boolean)?) -> Unit = {},
    onSelectPin: (String) -> Unit,
    onGoToKeypad: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val profilesList = remember { DEFAULT_PROFILES.values.toList() }
    val profReqs = remember(profilesList.size) { List(profilesList.size) { FocusRequester() } }
    val keypadBtnReq = remember { FocusRequester() }
    val closeBtnReq = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        onRegisterFocusRestorer {
            runCatching { (profReqs.firstOrNull() ?: closeBtnReq).requestFocus() }.isSuccess
        }
        delay(80)
        runCatching { (profReqs.firstOrNull() ?: closeBtnReq).requestFocus() }
    }
    DisposableEffect(Unit) {
        onDispose { onRegisterFocusRestorer(null) }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .zIndex(220f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(scale.dp(18f)),
            modifier = Modifier
                .width(scale.dp(740f))
                .shadow(scale.dp(28f), RoundedCornerShape(scale.dp(40f)))
                .clip(RoundedCornerShape(scale.dp(40f)))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD8E4F7))))
                .clickable(enabled = false) {}
                .padding(horizontal = scale.dp(44f), vertical = scale.dp(36f))
        ) {
            Text(
                text = "MI CUENTA · PERFILES",
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = scale.sp(38f),
                    color = Color(0xFF1D2A44)
                )
            )
            Text(
                text = "Selecciona un perfil guardado o introduce tu clave de 5 dígitos",
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = scale.sp(22f),
                    color = Color(0xFF4B5A78)
                )
            )

            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(10f)), modifier = Modifier.fillMaxWidth()) {
                profilesList.forEachIndexed { idx, prof ->
                    val active = prof.pin == currentPin
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(scale.dp(14f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(scale.dp(20f)))
                            .background(if (active) Color(0xFFE7F6EA) else Color.White)
                            .border(
                                scale.dp(2f),
                                if (active) Color(0xFF2FBF50) else Color(0xFFCFDCF2),
                                RoundedCornerShape(scale.dp(20f))
                            )
                            .focusProperties {
                                up = if (idx > 0) profReqs[idx - 1] else FocusRequester.Cancel
                                down = if (idx < profilesList.lastIndex) profReqs[idx + 1] else keypadBtnReq
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            }
                            .dashboardFocusable(
                                accentColor = palette.a1,
                                cornerRadius = scale.dp(20f),
                                focusScale = 1.02f,
                                focusRequester = profReqs[idx],
                                onClick = { onSelectPin(prof.pin) }
                            )
                            .padding(horizontal = scale.dp(18f), vertical = scale.dp(12f))
                    ) {
                        Text(text = prof.avatarEmoji, fontSize = scale.sp(30f))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prof.username,
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = scale.sp(24f),
                                    color = Color(0xFF1D2A44)
                                )
                            )
                            Text(
                                text = "${prof.title} · PIN ${prof.pin}",
                                style = TextStyle(
                                    fontFamily = DosisFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = scale.sp(18f),
                                    color = Color(0xFF4B5A78)
                                )
                            )
                        }
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF2FBF50))
                                    .padding(horizontal = scale.dp(14f), vertical = scale.dp(4f))
                            ) {
                                Text(
                                    text = "ACTIVO",
                                    style = TextStyle(
                                        fontFamily = DosisFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = scale.sp(16f),
                                        color = Color.White
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(16f))) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(scale.dp(62f))
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.a1, palette.a2)))
                        .focusProperties {
                            up = profReqs.lastOrNull() ?: FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = closeBtnReq
                        }
                        .dashboardFocusable(
                            accentColor = palette.a1,
                            cornerRadius = scale.dp(31f),
                            focusRequester = keypadBtnReq,
                            onClick = onGoToKeypad
                        )
                        .padding(horizontal = scale.dp(28f))
                ) {
                    Text(
                        text = "Introducir PIN",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = scale.sp(22f),
                            color = Color.White
                        )
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(scale.dp(62f))
                        .clip(CircleShape)
                        .background(Color(0xFF1D2A44))
                        .focusProperties {
                            up = profReqs.lastOrNull() ?: FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = keypadBtnReq
                            right = FocusRequester.Cancel
                        }
                        .dashboardFocusable(
                            accentColor = palette.a1,
                            cornerRadius = scale.dp(31f),
                            focusRequester = closeBtnReq,
                            onClick = onDismiss
                        )
                        .padding(horizontal = scale.dp(28f))
                ) {
                    Text(
                        text = "Cerrar",
                        style = TextStyle(
                            fontFamily = DosisFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = scale.sp(22f),
                            color = Color.White
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardInfoModal(
    kind: String,
    palette: DashboardAccentPalette,
    scale: StageScale,
    onRegisterFocusRestorer: ((() -> Boolean)?) -> Unit = {},
    onDismiss: () -> Unit
) {
    val isPremium = kind == "premium"
    val infoCloseFocus = remember { FocusRequester() }
    BackHandler { onDismiss() }
    LaunchedEffect(Unit) {
        onRegisterFocusRestorer { runCatching { infoCloseFocus.requestFocus() }.isSuccess }
        delay(80)
        runCatching { infoCloseFocus.requestFocus() }
    }
    DisposableEffect(Unit) {
        onDispose { onRegisterFocusRestorer(null) }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .zIndex(220f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(scale.dp(16f)),
            modifier = Modifier
                .width(scale.dp(680f))
                .shadow(scale.dp(28f), RoundedCornerShape(scale.dp(40f)))
                .clip(RoundedCornerShape(scale.dp(40f)))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD8E4F7))))
                .clickable(enabled = false) {}
                .padding(horizontal = scale.dp(44f), vertical = scale.dp(38f))
        ) {
            DashboardImage(
                source = if (isPremium) "res:premium" else "img/agenda.webp",
                modifier = Modifier.size(scale.dp(72f)),
                contentScale = ContentScale.Fit
            )
            Text(
                text = if (isPremium) "INSERT COINS PREMIUM" else "CONTACTO Y SOPORTE",
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = scale.sp(36f),
                    color = Color(0xFF1D2A44)
                )
            )
            Text(
                text = if (isPremium) {
                    "Acceso ilimitado al catálogo en la nube de Supabase, partidas guardadas en perfil, retos Speedrun y hasta 4 mandos móviles simultáneos por Wi-Fi."
                } else {
                    "Insert Coins · Launcher Retro para Android TV y Móvil.\nConectado en tiempo real a tu catálogo de Supabase y servidor local de mandos WebSocket."
                },
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = DosisFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = scale.sp(22f),
                    color = Color(0xFF4B5A78)
                )
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(scale.dp(64f))
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(palette.a1, palette.a2)))
                    .focusProperties {
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                    .dashboardFocusable(
                        accentColor = palette.a1,
                        cornerRadius = scale.dp(32f),
                        focusRequester = infoCloseFocus,
                        onClick = onDismiss
                    )
                    .padding(horizontal = scale.dp(34f))
            ) {
                Text(
                    text = "Cerrar",
                    style = TextStyle(
                        fontFamily = DosisFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = scale.sp(24f),
                        color = Color.White
                    )
                )
            }
        }
    }
}
