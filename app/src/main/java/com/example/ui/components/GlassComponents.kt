package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.haptics.VisualHapticState
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.haptics.liquidGlassJumpTransform
import com.example.ui.haptics.liquidGlassPulseOverlay
import com.example.ui.haptics.rememberVisualHapticState
import com.example.ui.theme.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * Primary Prism Warp Optical Liquid Glass Card backed by LiquidGlassSurface.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    borderColor: Color = Crimson,
    isHighlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val metrics = LocalPopupMetrics.current
    LiquidGlassSurface(
        modifier = modifier,
        shape = shape,
        cornerRadius = 22.dp,
        isHighlighted = isHighlighted,
        accentRimColor = borderColor,
        contentPadding = PaddingValues(metrics.cardPadding)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

// ===========================================================================
// CATEGORY 1: ACTION BUTTONS (Primary/Secondary Full & Compact Inline Actions)
// ===========================================================================

private val ACTION_CORNER = 16.dp
private val COMPACT_ACTION_CORNER = 10.dp

/**
 * Primary / Secondary full-width Prism Glass Action Button (`RoundedCornerShape(16.dp)`).
 * Uses `drawWithCache` and `Animatable` so touch-down compression and jump produce zero recompositions.
 */
@Composable
fun GlassActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPrimaryRed: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.945f,
        pressedIconScale = 0.86f,
        jumpHeightDp = 3.2f,
        jumpExpandScale = 1.028f,
        enabled = enabled
    )
    var touchPos by remember { mutableStateOf<Offset?>(null) }
    var btnSize by remember { mutableStateOf(IntSize.Zero) }

    val enabledAnim = remember { Animatable(if (enabled) 1f else 0f) }
    LaunchedEffect(enabled, reducedMotion) {
        enabledAnim.animateTo(
            targetValue = if (enabled) 1f else 0f,
            animationSpec = if (reducedMotion) tween(90) else tween(200, easing = FastOutSlowInEasing)
        )
    }

    val touchXAnim = remember { Animatable(0f) }
    val touchYAnim = remember { Animatable(0f) }
    LaunchedEffect(touchPos, btnSize, reducedMotion) {
        val target = touchPos ?: Offset(btnSize.width * 0.5f, btnSize.height * 0.2f)
        val spec = if (reducedMotion) tween<Float>(80) else spring(stiffness = Spring.StiffnessMediumLow)
        coroutineScope {
            launch { touchXAnim.animateTo(target.x, spec) }
            launch { touchYAnim.animateTo(target.y, spec) }
        }
    }

    val animatedTextColor by animateColorAsState(
        targetValue = if (enabled) HighlightWhite else MutedText,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(190),
        label = "GlassBtnTextColor"
    )

    val shape = RoundedCornerShape(ACTION_CORNER)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (metrics.isCompactHeight) 46.dp else 50.dp)
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .onSizeChanged { btnSize = it }
            .pointerInput(enabled) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.pressed }
                        touchPos = if (enabled && active != null) active.position else null
                    }
                }
            }
            .shadow(
                elevation = if (!enabled) 2.dp else if (isPrimaryRed) 10.dp else 5.dp,
                shape = shape,
                ambientColor = AmoledBlack,
                spotColor = if (isPrimaryRed) {
                    Crimson.copy(alpha = if (enabled) 0.48f else 0.12f)
                } else {
                    Crimson.copy(alpha = if (enabled) 0.18f else 0f)
                }
            )
            .clip(shape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) {
                    return@drawWithCache onDrawBehind {}
                }
                val rPx = min(ACTION_CORNER.toPx(), min(w, h) * 0.5f)
                val corner = CornerRadius(rPx, rPx)
                val disabledFillBrush = Brush.verticalGradient(
                    listOf(Color(0x99121216), Color(0xB309090B), Color(0xCC060608))
                )
                val activeFillBrush = Brush.verticalGradient(
                    colors = if (isPrimaryRed) {
                        listOf(Color(0xE63D0612), Color(0xE61F0208), Color(0xF20D0104))
                    } else {
                        listOf(Color(0xD918181D), Color(0xE60B0B0F))
                    }
                )
                val topSpecBrush = Brush.verticalGradient(
                    colors = listOf(HighlightWhite.copy(alpha = 0.24f), Color.Transparent),
                    startY = 0f,
                    endY = (h * 0.50f).coerceAtLeast(1f)
                )
                val innerInset = 1.4.dp.toPx()
                val innerR = (rPx - innerInset).coerceAtLeast(1f)
                val innerChromaticBrush = Brush.linearGradient(
                    colors = listOf(
                        ChromaticCyanEdge.copy(alpha = 0.34f),
                        Color.Transparent,
                        LiveRed.copy(alpha = 0.26f)
                    )
                )
                val disabledRimBrush = Brush.verticalGradient(
                    listOf(Color(0x30FFFFFF), Color(0x22FFFFFF), Color(0x1EFFFFFF))
                )
                val activeRimBrush = Brush.verticalGradient(
                    colors = if (isPrimaryRed) {
                        listOf(
                            HighlightWhite.copy(alpha = 0.62f),
                            LiveRed.copy(alpha = 0.85f),
                            DeepRed
                        )
                    } else {
                        listOf(
                            HighlightWhite.copy(alpha = 0.50f),
                            GlassHairlineWhite,
                            Color(0x33FFFFFF)
                        )
                    }
                )
                val pressRimOverlayBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.85f),
                        if (isPrimaryRed) LiveRed else ChromaticCyanEdge.copy(alpha = 0.55f),
                        if (isPrimaryRed) DeepRed else Color(0x44FFFFFF)
                    )
                )
                val innerStroke = Stroke(width = 0.85.dp.toPx())
                val baseBorderPx = 1.15.dp.toPx()
                val extraBorderPx = 0.35.dp.toPx()
                val spotRadius = (h * 1.4f).coerceAtLeast(1f)

                onDrawBehind {
                    val enabledFactor = enabledAnim.value.coerceIn(0f, 1f)
                    val touchGlow = if (enabled) visualState.highlightFactor else 0f
                    val jumpBoost = (-visualState.containerTranslationYDp).coerceIn(0f, 4f) / 3.2f
                    val animatedTouch = if (touchPos != null || touchGlow > 0.01f) {
                        Offset(touchXAnim.value, touchYAnim.value)
                    } else {
                        Offset(w * 0.5f, h * 0.2f)
                    }

                    drawRoundRect(brush = disabledFillBrush, cornerRadius = corner)
                    if (enabledFactor > 0.01f) {
                        drawRoundRect(brush = activeFillBrush, alpha = enabledFactor, cornerRadius = corner)
                    }

                    if (isPrimaryRed && enabledFactor > 0.01f && (touchGlow > 0.01f || jumpBoost > 0.01f)) {
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    LiveRed.copy(alpha = ((0.22f + 0.24f * touchGlow + 0.10f * jumpBoost) * enabledFactor).coerceIn(0f, 1f)),
                                    Crimson.copy(alpha = ((0.12f + 0.10f * touchGlow) * enabledFactor).coerceIn(0f, 1f)),
                                    Color.Transparent
                                ),
                                center = animatedTouch,
                                radius = (w * 0.58f).coerceAtLeast(1f)
                            ),
                            cornerRadius = corner
                        )
                    }

                    drawRoundRect(
                        brush = topSpecBrush,
                        alpha = (0.28f + 0.45f * enabledFactor + 0.32f * touchGlow + 0.20f * jumpBoost).coerceIn(0f, 1f),
                        cornerRadius = corner
                    )

                    if (touchGlow > 0.01f && enabledFactor > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HighlightWhite.copy(alpha = (0.26f * touchGlow * enabledFactor).coerceIn(0f, 1f)),
                                    Color.Transparent
                                ),
                                center = animatedTouch,
                                radius = spotRadius
                            ),
                            radius = spotRadius,
                            center = animatedTouch
                        )
                    }

                    if (w > innerInset * 4f && h > innerInset * 3f && enabledFactor > 0.01f) {
                        drawRoundRect(
                            brush = innerChromaticBrush,
                            alpha = (0.55f + 0.35f * jumpBoost + 0.20f * touchGlow) * enabledFactor,
                            topLeft = Offset(innerInset, innerInset),
                            size = Size(w - innerInset * 2f, h - innerInset * 2f),
                            cornerRadius = CornerRadius(innerR, innerR),
                            style = innerStroke
                        )
                    }

                    val stroke = Stroke(width = baseBorderPx + extraBorderPx * touchGlow)
                    drawRoundRect(brush = disabledRimBrush, alpha = 1f - enabledFactor, cornerRadius = corner, style = stroke)
                    if (enabledFactor > 0.01f) {
                        drawRoundRect(brush = activeRimBrush, alpha = enabledFactor, cornerRadius = corner, style = stroke)
                    }
                    if (touchGlow > 0.02f && enabledFactor > 0.01f) {
                        drawRoundRect(
                            brush = pressRimOverlayBrush,
                            alpha = (touchGlow * 0.85f * enabledFactor).coerceIn(0f, 1f),
                            cornerRadius = corner,
                            style = stroke
                        )
                    }
                }
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = ACTION_CORNER,
                pulseColor = if (isPrimaryRed) LiveRed else HighlightWhite
            )
            .liquidGlassClickable(
                enabled = enabled,
                interactionSource = visualState.interactionSource,
                indication = ripple(color = if (isPrimaryRed) LiveRed else HighlightWhite),
                role = Role.Button,
                tapHapticType = HapticEventType.TAP,
                visualState = visualState,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(
                horizontal = if (metrics.isCompactWidth) 12.dp else 18.dp,
                vertical = if (metrics.isCompactHeight) 9.dp else 12.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalVisualHapticState provides visualState) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            scaleX = visualState.iconScale
                            scaleY = visualState.iconScale
                        }
                    ) {
                        leadingIcon()
                    }
                    Spacer(modifier = Modifier.width(if (metrics.isCompactWidth) 6.dp else 8.dp))
                }
                AnimatedContent(
                    targetState = text,
                    transitionSpec = { OscMotion.numericTickTransition(reducedMotion) },
                    label = "GlassActionBtnText"
                ) { animatedText ->
                    Text(
                        text = animatedText,
                        style = OscTextStyles.SectionTitle.copy(
                            fontSize = if (metrics.isCompactWidth) 11.5.sp else OscTextStyles.SectionTitle.fontSize
                        ),
                        color = animatedTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Compact Inline Action Button (`RoundedCornerShape(10.dp)`) designed for header & sub-row controls
 * (`SPAWN`, `0, 64, 0`, `VIEW ALL`, `CODE ...`) with crisp proportions, tight alignment,
 * and zero vertical bloat inside card headers.
 */
@Composable
fun LiquidCompactActionButton(
    label: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.93f,
        pressedIconScale = 0.86f,
        jumpHeightDp = 2.6f,
        jumpExpandScale = 1.030f
    )
    val selectedAnim = remember { Animatable(if (isSelected) 1f else 0f) }
    LaunchedEffect(isSelected, reducedMotion) {
        selectedAnim.animateTo(
            targetValue = if (isSelected) 1f else 0f,
            animationSpec = if (reducedMotion) tween(80) else OscMotion.microSpring()
        )
    }

    val textColor by animateColorAsState(
        targetValue = if (isSelected || visualState.isPressedState) HighlightWhite else SecondaryText,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(180),
        label = "CompactActionTextColor"
    )

    val shape = RoundedCornerShape(COMPACT_ACTION_CORNER)

    Box(
        modifier = modifier
            .heightIn(min = 32.dp)
            .liquidGlassJumpTransform(visualState)
            .clip(shape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) {
                    return@drawWithCache onDrawBehind {}
                }
                val rPx = min(COMPACT_ACTION_CORNER.toPx(), min(w, h) * 0.5f)
                val corner = CornerRadius(rPx, rPx)
                val restingFillBrush = Brush.verticalGradient(listOf(Color(0xC814141A), Color(0xDB070709)))
                val selectedFillBrush = Brush.verticalGradient(listOf(Color(0xE64B0816), Color(0xEB210209)))
                val topGlintBrush = Brush.verticalGradient(
                    colors = listOf(HighlightWhite.copy(alpha = 0.18f), Color.Transparent),
                    startY = 0f,
                    endY = (h * 0.45f).coerceAtLeast(1f)
                )
                val restingBorderBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.24f),
                        ChromaticCyanEdge.copy(alpha = 0.26f),
                        Color(0x28FFFFFF)
                    )
                )
                val selectedBorderBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.62f),
                        LiveRed.copy(alpha = 0.90f)
                    )
                )
                val baseStrokePx = 0.9.dp.toPx()
                val extraStrokePx = 0.3.dp.toPx()

                onDrawBehind {
                    val s = selectedAnim.value.coerceIn(0f, 1f)
                    val pressGlow = visualState.highlightFactor
                    val jumpBoost = (-visualState.containerTranslationYDp).coerceIn(0f, 3f) / 2.6f

                    drawRoundRect(brush = restingFillBrush, cornerRadius = corner)
                    if (s > 0.01f) {
                        drawRoundRect(brush = selectedFillBrush, alpha = s, cornerRadius = corner)
                    }

                    drawRoundRect(
                        brush = topGlintBrush,
                        alpha = (0.40f + 0.35f * s + 0.35f * pressGlow + 0.20f * jumpBoost).coerceIn(0f, 1f),
                        cornerRadius = corner
                    )

                    if (pressGlow > 0.01f || jumpBoost > 0.01f) {
                        val glowStrength = maxOf(pressGlow, jumpBoost * 0.65f)
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HighlightWhite.copy(alpha = (0.20f * glowStrength).coerceIn(0f, 1f)),
                                    LiveRed.copy(alpha = (0.14f * glowStrength).coerceIn(0f, 1f)),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.5f, h * 0.3f),
                                radius = (w * 0.65f).coerceAtLeast(1f)
                            ),
                            cornerRadius = corner
                        )
                    }

                    val stroke = Stroke(width = baseStrokePx + extraStrokePx * maxOf(s, pressGlow))
                    drawRoundRect(brush = restingBorderBrush, alpha = 1f - s * 0.6f, cornerRadius = corner, style = stroke)
                    if (s > 0.01f || pressGlow > 0.01f) {
                        drawRoundRect(
                            brush = selectedBorderBrush,
                            alpha = maxOf(s, pressGlow * 0.72f).coerceIn(0f, 1f),
                            cornerRadius = corner,
                            style = stroke
                        )
                    }
                }
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = COMPACT_ACTION_CORNER,
                pulseColor = LiveRed
            )
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = LiveRed),
                role = Role.Button,
                tapHapticType = HapticEventType.SELECTION,
                visualState = visualState,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(
                horizontal = if (metrics.isCompactWidth) 9.dp else 12.dp,
                vertical = 6.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalVisualHapticState provides visualState) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            scaleX = visualState.iconScale
                            scaleY = visualState.iconScale
                        }
                    ) {
                        leadingIcon()
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    style = OscTextStyles.MicroLabel.copy(
                        fontSize = if (metrics.isVeryNarrowWidth) 9.5.sp else OscTextStyles.MicroLabel.fontSize
                    ),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Backward-compatible alias delegating to [LiquidCompactActionButton].
 */
@Composable
fun LiquidGlassPill(
    label: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null
) = LiquidCompactActionButton(
    label = label,
    isSelected = isSelected,
    onClick = onClick,
    modifier = modifier,
    onLongClick = onLongClick,
    leadingIcon = leadingIcon
)

// ===========================================================================
// CATEGORY 2: SEGMENTED CONTROLS (Concentric Mode & Fire Mode Selectors)
// ===========================================================================

/**
 * Unified Concentric Liquid Glass Segmented Control.
 *
 * Uses mathematically concentric radii (`outerCorner - padding = innerCorner`), a single zero-recomposition
 * `graphicsLayer`-driven sliding glass indicator, subtle integrated dividers between unselected segments,
 * and matched tab/indicator heights so selection sits flush inside the outer glass track.
 */
@Composable
fun <T> LiquidGlassSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    testTagProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (items.isEmpty()) return
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current

    val outerRadius = if (compact) 12.dp else 16.dp
    val trackPadding = if (compact) 3.dp else 4.dp
    val innerRadius = outerRadius - trackPadding // True concentric corner match: 16->12dp, 12->9dp
    val segmentHeight = if (compact) 32.dp else 40.dp
    val gap = if (compact) 3.dp else 4.dp

    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    var trackWidthPx by remember { mutableIntStateOf(0) }
    val gapPx = with(density) { gap.toPx() }
    val slotWidthPx = if (trackWidthPx > 0) {
        ((trackWidthPx.toFloat() - gapPx * (items.size - 1)) / items.size.toFloat()).coerceAtLeast(0f)
    } else {
        0f
    }
    val targetIndicatorXPx = (slotWidthPx + gapPx) * selectedIndex

    // Keep State<Float> reference and read inside graphicsLayer -> zero recomposition/relayout per frame!
    val indicatorXPxState = animateFloatAsState(
        targetValue = targetIndicatorXPx,
        animationSpec = if (reducedMotion) {
            tween(80)
        } else {
            spring(dampingRatio = 0.80f, stiffness = 420f)
        },
        label = "SegmentedIndicatorSlidePx"
    )

    val outerShape = RoundedCornerShape(outerRadius)
    val innerShape = RoundedCornerShape(innerRadius)

    val containerContent: @Composable BoxScope.() -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(segmentHeight)
                .onSizeChanged { trackWidthPx = it.width }
        ) {
            // Subtle vertical hairline dividers between non-active segments
            if (items.size > 1 && slotWidthPx > 4f) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(segmentHeight),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { idx, _ ->
                        Box(modifier = Modifier.weight(1f))
                        if (idx < items.lastIndex) {
                            val nearSelected = idx == selectedIndex || idx + 1 == selectedIndex
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(if (compact) 14.dp else 18.dp)
                                    .background(
                                        if (nearSelected) Color.Transparent else Color(0x1EFFFFFF)
                                    )
                            )
                        }
                    }
                }
            }

            // Integrated concentric sliding glass indicator (zero-recomposition translationX)
            if (slotWidthPx > 1f) {
                val slotWidthDp = with(density) { slotWidthPx.toDp() }
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = indicatorXPxState.value
                        }
                        .width(slotWidthDp)
                        .height(segmentHeight)
                        .clip(innerShape)
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            if (w <= 1f || h <= 1f) {
                                return@drawWithCache onDrawBehind {}
                            }
                            val rPx = min(innerRadius.toPx(), min(w, h) * 0.5f)
                            val cr = CornerRadius(rPx, rPx)
                            val fillBrush = Brush.verticalGradient(
                                colors = listOf(Color(0xDE4D0818), Color(0xEB240209))
                            )
                            val topGlintBrush = Brush.verticalGradient(
                                colors = listOf(HighlightWhite.copy(alpha = 0.16f), Color.Transparent),
                                startY = 0f,
                                endY = (h * 0.48f).coerceAtLeast(1f)
                            )
                            val rimBrush = Brush.verticalGradient(
                                colors = listOf(
                                    HighlightWhite.copy(alpha = 0.54f),
                                    LiveRed.copy(alpha = 0.86f)
                                )
                            )
                            val rimStroke = Stroke(width = 0.9.dp.toPx())
                            onDrawBehind {
                                drawRoundRect(brush = fillBrush, cornerRadius = cr)
                                drawRoundRect(brush = topGlintBrush, cornerRadius = cr)
                                drawRoundRect(brush = rimBrush, cornerRadius = cr, style = rimStroke)
                            }
                        }
                )
            }

            // Tab touch segments strictly matching track height & spacing
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(segmentHeight),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val isSelected = item == selectedItem
                    val visualState = rememberVisualHapticState(
                        pressedScale = 0.955f,
                        pressedIconScale = 0.93f,
                        jumpHeightDp = 2.0f,
                        jumpExpandScale = 1.020f
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected || visualState.isPressedState) HighlightWhite else SecondaryText,
                        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(180),
                        label = "SegmentLabelColor"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .liquidGlassJumpTransform(visualState)
                            .testTag(testTagProvider(item))
                            .clip(innerShape)
                            .drawWithCache {
                                val w = size.width
                                val h = size.height
                                if (w <= 1f || h <= 1f) {
                                    return@drawWithCache onDrawBehind {}
                                }
                                val rPx = min(innerRadius.toPx(), min(w, h) * 0.5f)
                                val cr = CornerRadius(rPx, rPx)
                                val touchBrush = Brush.radialGradient(
                                    colors = listOf(
                                        HighlightWhite.copy(alpha = 0.16f),
                                        LiveRed.copy(alpha = 0.12f),
                                        Color.Transparent
                                    ),
                                    center = Offset(w * 0.5f, h * 0.35f),
                                    radius = (w * 0.65f).coerceAtLeast(1f)
                                )
                                onDrawBehind {
                                    val pressGlow = visualState.highlightFactor
                                    if (pressGlow > 0.01f) {
                                        drawRoundRect(
                                            brush = touchBrush,
                                            alpha = pressGlow.coerceIn(0f, 1f),
                                            cornerRadius = cr
                                        )
                                    }
                                }
                            }
                            .liquidGlassPulseOverlay(
                                visualState = visualState,
                                cornerRadius = innerRadius,
                                pulseColor = LiveRed
                            )
                            .liquidGlassClickable(
                                interactionSource = visualState.interactionSource,
                                indication = ripple(color = LiveRed),
                                role = Role.Tab,
                                tapHapticType = HapticEventType.SELECTION,
                                visualState = visualState,
                                onClick = { onSelect(item) }
                            )
                            .padding(horizontal = if (compact) 8.dp else 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labelProvider(item),
                            style = OscTextStyles.MicroLabel.copy(
                                fontSize = when {
                                    metrics.isVeryNarrowWidth -> 9.sp
                                    compact -> 10.sp
                                    else -> OscTextStyles.MicroLabel.fontSize
                                }
                            ),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                scaleX = visualState.iconScale
                                scaleY = visualState.iconScale
                            }
                        )
                    }
                }
            }
        }
    }

    if (!compact) {
        LiquidGlassSurface(
            modifier = modifier.fillMaxWidth(),
            shape = outerShape,
            cornerRadius = outerRadius,
            accentRimColor = Crimson,
            contentPadding = PaddingValues(trackPadding),
            content = containerContent
        )
    } else {
        Box(
            modifier = modifier
                .clip(outerShape)
                .background(Color(0xD4040406))
                .border(0.9.dp, Color(0x28FFFFFF), outerShape)
                .padding(trackPadding),
            content = containerContent
        )
    }
}

// ===========================================================================
// CATEGORY 3: SELECTION BUTTONS (Circular Payload Size Selectors 32..512)
// ===========================================================================

/**
 * Standardized Circular Glass Selection Button (`CircleShape`) used for SFC payload sizes
 * (`32`, `64`, `128`, `256`, `512`), featuring balanced uniform circular geometry,
 * clean selected-state crimson fill/ring contrast, and physical press compression.
 */
@Composable
fun LiquidCircularSelectionButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 44.dp
) {
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.90f,
        pressedIconScale = 0.85f,
        jumpHeightDp = 2.8f,
        jumpExpandScale = 1.036f
    )
    val selectedAnim = remember { Animatable(if (isSelected) 1f else 0f) }
    LaunchedEffect(isSelected, reducedMotion) {
        selectedAnim.animateTo(
            targetValue = if (isSelected) 1f else 0f,
            animationSpec = if (reducedMotion) tween(80) else OscMotion.microSpring()
        )
    }
    val textColor by animateColorAsState(
        targetValue = if (isSelected || visualState.isPressedState) HighlightWhite else SecondaryText,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(180),
        label = "CircularSelectionTextColor"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(bounded = false, radius = diameter / 2f + 4.dp, color = LiveRed),
                role = Role.RadioButton,
                tapHapticType = HapticEventType.SELECTION,
                visualState = visualState,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(diameter)
                .clip(CircleShape)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) {
                        return@drawWithCache onDrawBehind {}
                    }
                    val r = size.minDimension / 2f
                    val c = Offset(w / 2f, h / 2f)
                    val restingFillBrush = Brush.verticalGradient(listOf(Color(0xCC16161C), Color(0xDF070709)))
                    val selectedFillBrush = Brush.radialGradient(
                        colors = listOf(Color(0xEB57091B), Color(0xF025020A), Color(0xF5110104)),
                        center = c,
                        radius = r
                    )
                    val topSpecBrush = Brush.verticalGradient(
                        colors = listOf(HighlightWhite.copy(alpha = 0.22f), Color.Transparent),
                        startY = 0f,
                        endY = (h * 0.50f).coerceAtLeast(1f)
                    )
                    val restingRimBrush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.30f),
                            ChromaticCyanEdge.copy(alpha = 0.22f),
                            Color(0x28FFFFFF)
                        )
                    )
                    val selectedRimBrush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.72f),
                            LiveRed,
                            Crimson
                        )
                    )
                    val baseStrokePx = 0.9.dp.toPx()
                    val activeStrokePx = 1.3.dp.toPx()

                    onDrawBehind {
                        val s = selectedAnim.value.coerceIn(0f, 1f)
                        val pressGlow = visualState.highlightFactor
                        val jumpBoost = (-visualState.containerTranslationYDp).coerceIn(0f, 3f) / 2.8f

                        drawCircle(brush = restingFillBrush, radius = r, center = c)
                        if (s > 0.01f) {
                            drawCircle(brush = selectedFillBrush, alpha = s, radius = r, center = c)
                        }

                        drawCircle(
                            brush = topSpecBrush,
                            alpha = (0.36f + 0.34f * s + 0.30f * pressGlow + 0.20f * jumpBoost).coerceIn(0f, 1f),
                            radius = r,
                            center = c
                        )

                        if (pressGlow > 0.01f) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        HighlightWhite.copy(alpha = (0.24f * pressGlow).coerceIn(0f, 1f)),
                                        LiveRed.copy(alpha = (0.18f * pressGlow).coerceIn(0f, 1f)),
                                        Color.Transparent
                                    ),
                                    center = c,
                                    radius = r
                                ),
                                radius = r,
                                center = c
                            )
                        }

                        drawCircle(
                            brush = restingRimBrush,
                            alpha = 1f - s * 0.7f,
                            radius = (r - baseStrokePx * 0.5f).coerceAtLeast(1f),
                            center = c,
                            style = Stroke(width = baseStrokePx)
                        )
                        if (s > 0.01f || pressGlow > 0.01f) {
                            drawCircle(
                                brush = selectedRimBrush,
                                alpha = maxOf(s, pressGlow * 0.75f).coerceIn(0f, 1f),
                                radius = (r - activeStrokePx * 0.5f).coerceAtLeast(1f),
                                center = c,
                                style = Stroke(width = activeStrokePx + 0.25f * pressGlow)
                            )
                        }
                    }
                }
                .liquidGlassPulseOverlay(
                    visualState = visualState,
                    cornerRadius = 999.dp,
                    pulseColor = LiveRed
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = OscTextStyles.NumericCompact,
                fontSize = if (diameter <= 38.dp) 10.5.sp else 11.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    scaleX = visualState.iconScale
                    scaleY = visualState.iconScale
                }
            )
        }
    }
}

// ===========================================================================
// CATEGORY 4: ICON BUTTONS (Circular Optical Glass Icon Controls)
// ===========================================================================

/**
 * Unified Circular Liquid Glass Icon Button aligned with [LiquidCircularPlayButton] geometry
 * (matching border thickness, top specular glint, cyan/crimson dispersion rim, and press-and-jump).
 */
@Composable
fun LiquidCircularIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 44.dp,
    badgeCount: Int = 0,
    testTagName: String? = null,
    content: @Composable (VisualHapticState) -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.90f,
        pressedIconScale = 0.85f,
        jumpHeightDp = 3.5f,
        jumpExpandScale = 1.040f
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .let { if (testTagName != null) it.testTag(testTagName) else it }
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(bounded = false, radius = diameter / 2f + 4.dp, color = LiveRed),
                role = Role.Button,
                tapHapticType = HapticEventType.TAP,
                visualState = visualState,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(diameter)
                .shadow(
                    elevation = 7.dp,
                    shape = CircleShape,
                    ambientColor = AmoledBlack,
                    spotColor = LiveRed.copy(alpha = 0.36f)
                )
                .clip(CircleShape)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) {
                        return@drawWithCache onDrawBehind {}
                    }
                    val r = size.minDimension / 2f
                    val c = Offset(w / 2f, h / 2f)
                    val baseFillBrush = Brush.radialGradient(
                        colors = listOf(Color(0xD9191920), Color(0xEB08080B), Color(0xFA030304)),
                        center = c,
                        radius = r
                    )
                    val topSpecBrush = Brush.verticalGradient(
                        colors = listOf(HighlightWhite.copy(alpha = 0.24f), Color.Transparent),
                        startY = 0f,
                        endY = (h * 0.50f).coerceAtLeast(1f)
                    )
                    val innerChromaticBrush = Brush.linearGradient(
                        colors = listOf(
                            ChromaticCyanEdge.copy(alpha = 0.34f),
                            Color.Transparent,
                            LiveRed.copy(alpha = 0.28f)
                        )
                    )
                    val restingRimBrush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.56f),
                            ChromaticCyanEdge.copy(alpha = 0.28f),
                            Crimson.copy(alpha = 0.72f)
                        )
                    )
                    val activeRimBrush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.85f),
                            ChromaticCyanEdge.copy(alpha = 0.42f),
                            LiveRed
                        )
                    )
                    val innerRadius = (r - 2.dp.toPx()).coerceAtLeast(1f)
                    val outerRadius = (r - 0.6.dp.toPx()).coerceAtLeast(1f)
                    val innerStroke = Stroke(width = 0.85.dp.toPx())
                    val baseRimPx = 1.05.dp.toPx()
                    val extraRimPx = 0.35.dp.toPx()

                    onDrawBehind {
                        val pressGlow = visualState.highlightFactor
                        val jumpBoost = (-visualState.containerTranslationYDp).coerceIn(0f, 4f) / 3.5f

                        drawCircle(brush = baseFillBrush, radius = r, center = c)
                        drawCircle(
                            brush = topSpecBrush,
                            alpha = (0.45f + 0.35f * pressGlow + 0.25f * jumpBoost).coerceIn(0f, 1f),
                            radius = r,
                            center = c
                        )

                        if (pressGlow > 0.01f || jumpBoost > 0.01f) {
                            val glow = maxOf(pressGlow, jumpBoost * 0.7f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        HighlightWhite.copy(alpha = (0.24f * glow).coerceIn(0f, 1f)),
                                        LiveRed.copy(alpha = (0.20f * glow).coerceIn(0f, 1f)),
                                        Color.Transparent
                                    ),
                                    center = c,
                                    radius = (r * 1.05f).coerceAtLeast(1f)
                                ),
                                radius = r,
                                center = c
                            )
                        }

                        drawCircle(
                            brush = innerChromaticBrush,
                            alpha = (0.55f + 0.35f * jumpBoost + 0.15f * pressGlow).coerceIn(0f, 1f),
                            radius = innerRadius,
                            center = c,
                            style = innerStroke
                        )

                        val rimStroke = Stroke(width = baseRimPx + extraRimPx * pressGlow)
                        drawCircle(
                            brush = restingRimBrush,
                            alpha = 1f - pressGlow * 0.4f,
                            radius = outerRadius,
                            center = c,
                            style = rimStroke
                        )
                        if (pressGlow > 0.01f || jumpBoost > 0.01f) {
                            drawCircle(
                                brush = activeRimBrush,
                                alpha = maxOf(pressGlow, jumpBoost * 0.65f).coerceIn(0f, 1f),
                                radius = outerRadius,
                                center = c,
                                style = rimStroke
                            )
                        }
                    }
                }
                .liquidGlassPulseOverlay(
                    visualState = visualState,
                    cornerRadius = 999.dp,
                    pulseColor = LiveRed
                ),
            contentAlignment = Alignment.Center
        ) {
            content(visualState)
        }

        AnimatedVisibility(
            visible = badgeCount > 0,
            enter = OscMotion.badgeEnter(reducedMotion),
            exit = OscMotion.badgeExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 1.dp, y = (-1).dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        scaleX = visualState.iconScale
                        scaleY = visualState.iconScale
                    }
                    .clip(CircleShape)
                    .background(LiveRed)
                    .border(0.9.dp, HighlightWhite.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = badgeCount,
                    transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                    label = "IconButtonBadgeCount"
                ) { count ->
                    Text(
                        text = count.toString(),
                        style = OscTextStyles.NumericCompact,
                        fontSize = 9.sp,
                        color = HighlightWhite
                    )
                }
            }
        }
    }
}

/**
 * Shared Circular Optical History Button with animated count badge, rewind tilt, and press-and-jump physics.
 */
@Composable
fun HeaderHistoryButton(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTagName: String = "history_button"
) {
    val metrics = LocalPopupMetrics.current
    val diameter = if (metrics.isCompactWidth) 38.dp else 44.dp

    LiquidCircularIconButton(
        onClick = onClick,
        modifier = modifier,
        diameter = diameter,
        badgeCount = count,
        testTagName = testTagName
    ) { visualState ->
        val rewindTiltState = animateFloatAsState(
            targetValue = if (visualState.isPressedState && !visualState.reducedMotion) -20f else 0f,
            animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
            label = "HistoryRewindTilt"
        )
        Icon(
            imageVector = Icons.Default.History,
            contentDescription = "Open Firing History ($count)",
            tint = HighlightWhite,
            modifier = Modifier
                .size(if (metrics.isCompactWidth) 17.dp else 19.dp)
                .graphicsLayer {
                    scaleX = visualState.iconScale
                    scaleY = visualState.iconScale
                    rotationZ = rewindTiltState.value
                }
        )
    }
}

// ===========================================================================
// PARAMETER WELLS & READ-ONLY STATUS BADGE
// ===========================================================================

/**
 * Recessed optical smoked-obsidian glass lens well for coordinate and parameter entry,
 * equipped with press-and-jump feedback & prism bevel edge dispersion.
 */
@Composable
fun LiquidGlassWell(
    label: String,
    value: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.955f,
        pressedIconScale = 0.90f,
        jumpHeightDp = 2.4f,
        jumpExpandScale = 1.022f
    )

    val valueUpdateShimmer = remember { Animatable(0f) }
    var lastObservedValue by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != lastObservedValue) {
            lastObservedValue = value
            if (!isActive && !reducedMotion) {
                valueUpdateShimmer.snapTo(0.85f)
                valueUpdateShimmer.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
            }
        }
    }

    val activeAnim = remember { Animatable(if (isActive) 1f else 0f) }
    LaunchedEffect(isActive, reducedMotion) {
        activeAnim.animateTo(
            targetValue = if (isActive) 1f else 0f,
            animationSpec = tween(if (reducedMotion) 90 else 220)
        )
    }

    val labelColor by animateColorAsState(
        targetValue = if (isActive || visualState.isPressedState) LiveRed else SecondaryText,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(190),
        label = "WellLabelColor"
    )

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .heightIn(min = if (metrics.isCompactHeight) 50.dp else 58.dp)
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .shadow(
                elevation = if (isActive) 8.dp else 2.dp,
                shape = shape,
                ambientColor = AmoledBlack,
                spotColor = if (isActive) LiveRed.copy(alpha = 0.45f) else AmoledBlack
            )
            .clip(shape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) {
                    return@drawWithCache onDrawBehind {}
                }
                val r = 14.dp.toPx()
                val corner = CornerRadius(r, r)
                val baseWellBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xEB040406), Color(0xDF09090D), Color(0xD4101016))
                )
                val depthBevelBrush = Brush.verticalGradient(
                    colors = listOf(
                        AmoledBlack.copy(alpha = 0.7f),
                        Color.Transparent,
                        HighlightWhite.copy(alpha = 0.08f)
                    )
                )
                val restingRimBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.18f),
                        ChromaticCyanEdge.copy(alpha = 0.18f),
                        Color(0x2EFFFFFF)
                    )
                )
                val activeRimBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.65f),
                        LiveRed,
                        Crimson.copy(alpha = 0.70f)
                    )
                )
                val inset = min(10.dp.toPx(), w * 0.25f)
                val glintY = 1.dp.toPx()
                val glintStrokePx = 1.dp.toPx()
                val restingStroke = Stroke(width = 0.9.dp.toPx())
                val activeStroke = Stroke(width = 1.35.dp.toPx())
                val restingGlintBrush = Brush.horizontalGradient(
                    listOf(Color.Transparent, HighlightWhite.copy(alpha = 0.45f), Color.Transparent)
                )
                val activeGlintBrush = Brush.horizontalGradient(
                    listOf(Color.Transparent, LiveRed.copy(alpha = 0.90f), Color.Transparent)
                )

                onDrawBehind {
                    val activeProgress = activeAnim.value.coerceIn(0f, 1f)
                    val pressGlow = visualState.highlightFactor
                    val jumpBoost = (-visualState.containerTranslationYDp).coerceIn(0f, 3f) / 2.4f

                    drawRoundRect(brush = baseWellBrush, cornerRadius = corner)

                    val combinedGlow = maxOf(activeProgress, pressGlow * 0.78f, valueUpdateShimmer.value * 0.55f)
                    if (combinedGlow > 0.01f) {
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    LiveRed.copy(alpha = (0.24f * combinedGlow).coerceIn(0f, 1f)),
                                    DeepRed.copy(alpha = (0.14f * combinedGlow).coerceIn(0f, 1f)),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.5f, h * (0.65f - 0.15f * pressGlow)),
                                radius = (maxOf(w, h) * 0.78f).coerceAtLeast(1f)
                            ),
                            cornerRadius = corner
                        )
                    }

                    drawRoundRect(
                        brush = depthBevelBrush,
                        alpha = (0.78f + 0.22f * pressGlow + 0.14f * jumpBoost).coerceIn(0f, 1f),
                        cornerRadius = corner
                    )

                    if (w - inset > inset + 1f) {
                        drawLine(
                            brush = if (activeProgress > 0.5f) activeGlintBrush else restingGlintBrush,
                            alpha = (0.55f + 0.45f * maxOf(activeProgress, pressGlow)).coerceIn(0f, 1f),
                            start = Offset(inset, glintY),
                            end = Offset(max(w - inset, inset + 1f), glintY),
                            strokeWidth = glintStrokePx + 0.3f * pressGlow
                        )
                    }

                    drawRoundRect(
                        brush = restingRimBrush,
                        alpha = 1f - activeProgress * 0.65f,
                        cornerRadius = corner,
                        style = restingStroke
                    )
                    if (activeProgress > 0.01f || pressGlow > 0.01f) {
                        drawRoundRect(
                            brush = activeRimBrush,
                            alpha = maxOf(activeProgress, pressGlow * 0.65f).coerceIn(0f, 1f),
                            cornerRadius = corner,
                            style = if (activeProgress > 0.5f) activeStroke else restingStroke
                        )
                    }
                }
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = 14.dp,
                pulseColor = LiveRed
            )
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = LiveRed),
                role = Role.Button,
                tapHapticType = HapticEventType.TAP,
                visualState = visualState,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(
                horizontal = if (metrics.isCompactWidth) 8.dp else 12.dp,
                vertical = if (metrics.isCompactHeight) 7.dp else 9.dp
            )
    ) {
        Column(verticalArrangement = Arrangement.Center) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = label,
                    transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                    label = "WellLabelTransition",
                    modifier = Modifier.weight(1f, fill = false)
                ) { animatedLabel ->
                    Text(
                        text = animatedLabel,
                        style = OscTextStyles.MicroLabel,
                        fontSize = if (metrics.isVeryNarrowWidth) 8.sp else 9.5.sp,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (sublabel != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    AnimatedContent(
                        targetState = sublabel,
                        transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                        label = "WellSublabelTransition"
                    ) { animatedSublabel ->
                        Text(
                            text = animatedSublabel,
                            style = OscTextStyles.MicroLabel,
                            fontSize = if (metrics.isVeryNarrowWidth) 7.5.sp else 8.5.sp,
                            color = MutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = if (value.isEmpty()) "0" else value,
                style = OscTextStyles.NumericInput.copy(
                    fontSize = if (metrics.isVeryNarrowWidth) 14.sp else OscTextStyles.NumericInput.fontSize
                ),
                color = HighlightWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    scaleX = visualState.iconScale
                    scaleY = visualState.iconScale
                }
            )
        }
    }
}

/**
 * Optical Status Capsule for READY / ERROR indicator with smooth animated color & dot transition.
 * Kept visually distinct from interactive buttons using capsule badge geometry.
 */
@Composable
fun StatusBadge(
    isValid: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val targetAccent = if (isValid) StatusReadyGreen else LiveRed
    val targetBg = if (isValid) StatusReadyBg else StatusErrorBg
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(),
        label = "StatusBadgeAccent"
    )
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(),
        label = "StatusBadgeBg"
    )
    val dotScaleState = animateFloatAsState(
        targetValue = if (isValid) 1.0f else 1.2f,
        animationSpec = if (reducedMotion) {
            tween(80)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "StatusDotScale"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(0.9.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .graphicsLayer {
                    scaleX = dotScaleState.value
                    scaleY = dotScaleState.value
                }
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(modifier = Modifier.width(6.dp))
        AnimatedContent(
            targetState = isValid,
            transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
            label = "StatusBadgeTextTransition"
        ) { valid ->
            Text(
                text = if (valid) "READY" else "ERROR",
                style = OscTextStyles.MicroLabel,
                fontSize = 10.sp,
                color = HighlightWhite
            )
        }
    }
}
