package com.example.dashboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.InputModeController
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

val LocalDashboardFocusEnabled = staticCompositionLocalOf { true }

/**
 * Proportional unit helper matching index.html's 1920x1080 `--u` stage scaling.
 */
class StageScale(val uDp: Float) {
    fun dp(px: Float): Dp = (px * uDp).dp
    fun sp(px: Float): TextUnit = (px * uDp).sp
}

/**
 * Renders any dashboard image source:
 * - "res:mandos" / "res:premium" -> Android Vector Drawable
 * - "asset:..." or relative dashboard asset path -> file:///android_asset/dashboard/...
 * - "http..." -> network image via Coil
 */
@Composable
fun DashboardImage(
    source: String?,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    onError: (() -> Unit)? = null,
    onSuccess: (() -> Unit)? = null
) {
    val context = LocalContext.current
    if (source.isNullOrBlank()) return

    when {
        source == "res:mandos" || source.endsWith("mandos.svg") -> {
            Image(
                painter = painterResource(id = R.drawable.ic_pill_mandos),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        source == "res:premium" || source.endsWith("premium.svg") -> {
            Image(
                painter = painterResource(id = R.drawable.ic_pill_premium),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        source == "res:arcade" -> {
            Image(
                painter = painterResource(id = R.drawable.img_arcade_icon),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        source == "res:arcade_hero" -> {
            Image(
                painter = painterResource(id = R.drawable.img_arcade_hero),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        source == "res:arcade_metal" -> {
            Image(
                painter = painterResource(id = R.drawable.img_arcade_metal),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        source == "res:arcade_fighter" -> {
            Image(
                painter = painterResource(id = R.drawable.img_arcade_fighter),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        source == "res:arcade_disc" -> {
            Image(
                painter = painterResource(id = R.drawable.img_arcade_disc),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        source == "res:arcade_poster" -> {
            Image(
                painter = painterResource(id = R.drawable.bg_arcade_home_poster),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        else -> {
            val resolvedModel = remember(source) {
                when {
                    source.startsWith("asset:") -> "file:///android_asset/dashboard/${source.removePrefix("asset:")}"
                    source.startsWith("http://") || source.startsWith("https://") || source.startsWith("file://") -> source
                    else -> "file:///android_asset/dashboard/$source"
                }
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(resolvedModel)
                    .crossfade(false)
                    .build(),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                onError = { onError?.invoke() },
                onSuccess = { onSuccess?.invoke() }
            )
        }
    }
}

/**
 * Hardware-accelerated animated WebP / GIF player using ImageDecoder (API 28+)
 * for `gifbg.webp` and `img/chim.gif`.
 */
@Composable
fun AnimatedAssetImage(
    assetRelativePath: String,
    modifier: Modifier = Modifier,
    scaleType: ImageView.ScaleType = ImageView.ScaleType.CENTER_CROP,
    @androidx.annotation.DrawableRes drawableRes: Int? = null
) {
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                this.scaleType = scaleType
                if (drawableRes != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        try {
                            val source = ImageDecoder.createSource(ctx.resources, drawableRes)
                            val drawable = ImageDecoder.decodeDrawable(source)
                            if (drawable is AnimatedImageDrawable) {
                                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            }
                            setImageDrawable(drawable)
                            (drawable as? Animatable)?.start()
                        } catch (_: Throwable) {
                            runCatching {
                                setImageBitmap(android.graphics.BitmapFactory.decodeResource(ctx.resources, drawableRes))
                            }
                        }
                    } else {
                        runCatching {
                            setImageBitmap(android.graphics.BitmapFactory.decodeResource(ctx.resources, drawableRes))
                        }
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    try {
                        val source = ImageDecoder.createSource(ctx.assets, "dashboard/$assetRelativePath")
                        val drawable = ImageDecoder.decodeDrawable(source)
                        if (drawable is AnimatedImageDrawable) {
                            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        }
                        setImageDrawable(drawable)
                        (drawable as? Animatable)?.start()
                    } catch (_: Throwable) {
                        runCatching {
                            ctx.assets.open("dashboard/$assetRelativePath").use { stream ->
                                setImageBitmap(android.graphics.BitmapFactory.decodeStream(stream))
                            }
                        }
                    }
                } else {
                    runCatching {
                        ctx.assets.open("dashboard/$assetRelativePath").use { stream ->
                            setImageBitmap(android.graphics.BitmapFactory.decodeStream(stream))
                        }
                    }
                }
            }
        },
        modifier = modifier
    )
}

/**
 * Replicates `[data-f]` / `[data-f].f` from index.html:
 * - smooth spring scale to 1.07 on focus/hover
 * - crisp white inner ring + outer accent ring + soft accent halo
 */
fun Modifier.dashboardFocusable(
    accentColor: Color,
    cornerRadius: Dp,
    enabled: Boolean = true,
    focusScale: Float = 1.07f,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val context = LocalContext.current
    val globalFocusEnabled = LocalDashboardFocusEnabled.current
    val effectiveEnabled = enabled && globalFocusEnabled
    val isGamepadMode by InputModeController.isGamepadMode.collectAsStateWithLifecycle()

    var isFocused by remember { mutableStateOf(false) }
    val nodeToken = remember { System.identityHashCode(Any()) }
    DisposableEffect(nodeToken) {
        onDispose {
            InputModeController.updateNodeFocus(nodeToken, false)
        }
    }
    LaunchedEffect(effectiveEnabled) {
        if (!effectiveEnabled && isFocused) {
            isFocused = false
            InputModeController.updateNodeFocus(nodeToken, false)
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val active = effectiveEnabled && (isFocused || (!isGamepadMode && isHovered))

    val scale by animateFloatAsState(
        targetValue = if (active) focusScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dash_focus_scale"
    )

    val shape: Shape = RoundedCornerShape(cornerRadius)
    val pointerIcon = if (!isGamepadMode && effectiveEnabled) {
        CustomPointerIcons.getComposeHand(context)
    } else {
        CustomPointerIcons.getNullComposePointer(context)
    }

    this
        .zIndex(if (active) 5f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusProperties { canFocus = effectiveEnabled }
        .onFocusChanged {
            isFocused = it.isFocused
            InputModeController.updateNodeFocus(nodeToken, it.isFocused)
            if (it.isFocused) onFocused?.invoke()
        }
        .hoverable(interactionSource = interactionSource, enabled = effectiveEnabled && !isGamepadMode)
        .drawBehind {
            if (active) {
                val radiusPx = cornerRadius.toPx()
                drawIntoCanvas { canvas ->
                    val paint = Paint().apply {
                        asFrameworkPaint().apply {
                            isAntiAlias = true
                            color = accentColor.copy(alpha = 0.55f).toArgb()
                            maskFilter = android.graphics.BlurMaskFilter(
                                18f.coerceAtLeast(1f),
                                android.graphics.BlurMaskFilter.Blur.OUTER
                            )
                        }
                    }
                    canvas.drawRoundRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        radiusX = radiusPx,
                        radiusY = radiusPx,
                        paint = paint
                    )
                }
            }
        }
        .then(
            if (active) {
                Modifier
                    .border(width = 3.5.dp, color = accentColor, shape = shape)
                    .border(width = 2.dp, color = Color.White, shape = shape)
            } else Modifier
        )
        .pointerHoverIcon(pointerIcon)
        .focusable(enabled = effectiveEnabled)
        .clickable(
            enabled = effectiveEnabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

object CustomPointerIcons {
    private var cachedNativeHand: android.view.PointerIcon? = null
    private var cachedComposeHand: PointerIcon? = null
    private var cachedNullNative: android.view.PointerIcon? = null
    private var cachedNullCompose: PointerIcon? = null

    fun getNativeHand(context: Context): android.view.PointerIcon? {
        cachedNativeHand?.let { return it }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
        return runCatching {
            val drawable = ContextCompat.getDrawable(context, R.drawable.ic_pointer_hand)
                ?: return@runCatching null
            val density = context.resources.displayMetrics.density
            val sizePx = (34f * density).roundToInt().coerceIn(32, 96)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            val hotX = (10.8f / 32f) * sizePx
            val hotY = (3.0f / 32f) * sizePx
            android.view.PointerIcon.create(bitmap, hotX, hotY).also {
                cachedNativeHand = it
            }
        }.getOrNull()
    }

    fun getComposeHand(context: Context): PointerIcon {
        cachedComposeHand?.let { return it }
        val native = getNativeHand(context) ?: return PointerIcon.Hand
        return PointerIcon(native).also { cachedComposeHand = it }
    }

    fun getNullNativePointer(context: Context): android.view.PointerIcon? {
        cachedNullNative?.let { return it }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
        return runCatching {
            android.view.PointerIcon.getSystemIcon(context, android.view.PointerIcon.TYPE_NULL)
                .also { cachedNullNative = it }
        }.getOrNull()
    }

    fun getNullComposePointer(context: Context): PointerIcon {
        cachedNullCompose?.let { return it }
        val native = getNullNativePointer(context) ?: return PointerIcon.Default
        return PointerIcon(native).also { cachedNullCompose = it }
    }
}

@Composable
fun GlossyCardContainer(
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center, content = content)
}

/**
 * Tracks TV Box / Air-Mouse / Mouse pointer movement without consuming events and renders
 * the crisp hand cursor icon matching index.html whenever a hardware pointer moves.
 * Immediately hides all pointers whenever a synced or hardware gamepad is active.
 */
@Composable
fun DashboardPointerOverlay(
    enabled: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isGamepadMode by InputModeController.isGamepadMode.collectAsStateWithLifecycle()
    val showPointer = enabled && !isGamepadMode

    val nativePointer = remember(context) { CustomPointerIcons.getNativeHand(context) }
    val nullNativePointer = remember(context) { CustomPointerIcons.getNullNativePointer(context) }
    val composePointer = remember(context) { CustomPointerIcons.getComposeHand(context) }
    val nullComposePointer = remember(context) { CustomPointerIcons.getNullComposePointer(context) }

    LaunchedEffect(showPointer, nativePointer, nullNativePointer) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val targetIcon = if (showPointer) nativePointer else nullNativePointer
            runCatching {
                view.pointerIcon = targetIcon
                view.rootView?.pointerIcon = targetIcon
                (context as? android.app.Activity)?.window?.decorView?.pointerIcon = targetIcon
            }
        }
    }

    var pointerPos by remember { mutableStateOf<Offset?>(null) }
    var lastMoveAt by remember { mutableLongStateOf(0L) }
    var visible by remember { mutableStateOf(false) }

    val useFallbackOverlay = nativePointer == null

    LaunchedEffect(isGamepadMode) {
        if (isGamepadMode) {
            visible = false
        }
    }

    LaunchedEffect(lastMoveAt, showPointer, useFallbackOverlay) {
        if (useFallbackOverlay && showPointer && lastMoveAt > 0L) {
            visible = true
            delay(2800)
            visible = false
        } else {
            visible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerHoverIcon(
                icon = if (showPointer) composePointer else nullComposePointer,
                overrideDescendants = !showPointer
            )
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var prevMousePos: Offset? = null
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val mouseChange = event.changes.firstOrNull {
                            it.type == PointerType.Mouse || it.type == PointerType.Stylus
                        }
                        if (mouseChange != null) {
                            val isExplicit = event.type == PointerEventType.Enter ||
                                event.type == PointerEventType.Press
                            val moved = prevMousePos?.let { prev ->
                                hypot(
                                    (mouseChange.position.x - prev.x).toDouble(),
                                    (mouseChange.position.y - prev.y).toDouble()
                                ) >= 3.5
                            } ?: true
                            if (isExplicit || (event.type == PointerEventType.Move && moved)) {
                                prevMousePos = mouseChange.position
                                pointerPos = mouseChange.position
                                lastMoveAt = System.currentTimeMillis()
                                InputModeController.onPointerMotion(
                                    mouseChange.position.x,
                                    mouseChange.position.y,
                                    forceShow = isExplicit
                                )
                            } else if (event.type == PointerEventType.Exit) {
                                visible = false
                            }
                        } else if (event.type == PointerEventType.Exit ||
                            event.changes.any { it.type == PointerType.Touch }
                        ) {
                            visible = false
                        }
                    }
                }
            }
    ) {
        content()

        val pos = pointerPos
        if (useFallbackOverlay && showPointer && visible && pos != null) {
            Image(
                painter = painterResource(id = R.drawable.ic_pointer_hand),
                contentDescription = null,
                modifier = Modifier
                    .zIndex(999f)
                    .offset { IntOffset((pos.x - 12f).roundToInt(), (pos.y - 4f).roundToInt()) }
                    .size(34.dp)
            )
        }
    }
}
