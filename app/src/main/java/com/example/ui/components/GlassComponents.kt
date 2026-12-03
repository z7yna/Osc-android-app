package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.haptics.animatedHighlightFactor
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.haptics.liquidGlassPulseOverlay
import com.example.ui.haptics.rememberVisualHapticState
import com.example.ui.theme.*
import kotlin.math.max
import kotlin.math.min

/**
 * Primary Optical Liquid Glass Card backed by LiquidGlassSurface.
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

/**
 * Touch-reactive Optical Glass Pill / Action Button with physical press compression,
 * spring rebound, reflection shift, and single long-press glass pulse.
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
        pressedScale = 0.955f,
        pressedIconScale = 0.86f,
        enabled = enabled
    )
    var touchPos by remember { mutableStateOf<Offset?>(null) }
    var btnSize by remember { mutableStateOf(IntSize.Zero) }

    val enabledFactorRaw by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = if (reducedMotion) tween(90) else tween(200, easing = FastOutSlowInEasing),
        label = "GlassBtnEnabledFactor"
    )
    val enabledFactor = enabledFactorRaw.coerceIn(0f, 1f)
    val touchGlow = visualState.animatedHighlightFactor(enabled)
    val animatedElevation by animateDpAsState(
        targetValue = when {
            !enabled -> 3.dp
            visualState.isPressedState -> if (isPrimaryRed) 6.dp else 3.dp
            isPrimaryRed -> 18.dp
            else -> 8.dp
        },
        animationSpec = if (reducedMotion) tween(80) else OscMotion.dpSpring(),
        label = "GlassBtnElevation"
    )
    val animatedTouch by animateOffsetAsState(
        targetValue = touchPos ?: Offset(btnSize.width * 0.5f, btnSize.height * 0.2f),
        animationSpec = if (reducedMotion) tween(80) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "GlassBtnTouch"
    )
    val animatedTextColor by animateColorAsState(
        targetValue = if (enabled) HighlightWhite else MutedText,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(190),
        label = "GlassBtnTextColor"
    )

    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (metrics.isCompactHeight) 48.dp else 54.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = visualState.containerScale
                scaleY = visualState.containerScale
            }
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
                elevation = animatedElevation,
                shape = shape,
                ambientColor = AmoledBlack,
                spotColor = if (isPrimaryRed) {
                    androidx.compose.ui.graphics.lerp(
                        Crimson.copy(alpha = 0.14f),
                        LiveRed.copy(alpha = 0.55f + 0.25f * touchGlow),
                        enabledFactor
                    )
                } else {
                    Crimson.copy(alpha = (0.2f + 0.2f * touchGlow) * enabledFactor)
                }
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = if (isPrimaryRed) {
                        listOf(
                            androidx.compose.ui.graphics.lerp(Color(0x99121216), Color(0xE63D0612), enabledFactor),
                            androidx.compose.ui.graphics.lerp(Color(0xB309090B), Color(0xE61F0208), enabledFactor),
                            androidx.compose.ui.graphics.lerp(Color(0xCC060608), Color(0xF20D0104), enabledFactor)
                        )
                    } else {
                        listOf(
                            androidx.compose.ui.graphics.lerp(Color(0x99121216), Color(0xD918181D), enabledFactor),
                            androidx.compose.ui.graphics.lerp(Color(0xB309090B), Color(0xE60B0B0F), enabledFactor)
                        )
                    }
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@drawBehind
                val radius = h / 2f

                if (isPrimaryRed && enabledFactor > 0.01f) {
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LiveRed.copy(alpha = (0.26f + 0.26f * touchGlow) * enabledFactor),
                                Crimson.copy(alpha = (0.14f + 0.10f * touchGlow) * enabledFactor),
                                Color.Transparent
                            ),
                            center = animatedTouch,
                            radius = (w * 0.58f).coerceAtLeast(1f)
                        ),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }

                // Specular top glass curve brightens subtly under finger compression
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = (0.06f + 0.14f * enabledFactor) + 0.14f * touchGlow),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = (h * (0.52f - 0.08f * touchGlow)).coerceAtLeast(1f)
                    ),
                    cornerRadius = CornerRadius(radius, radius)
                )

                val spotRadius = (h * 1.45f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.28f * touchGlow * enabledFactor),
                            Color.Transparent
                        ),
                        center = animatedTouch,
                        radius = spotRadius
                    ),
                    radius = spotRadius,
                    center = animatedTouch
                )

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = (0.18f + 0.37f * enabledFactor) + 0.28f * touchGlow),
                            if (isPrimaryRed) {
                                androidx.compose.ui.graphics.lerp(
                                    Color(0x28FFFFFF),
                                    LiveRed.copy(alpha = 0.78f + 0.18f * touchGlow),
                                    enabledFactor
                                )
                            } else {
                                androidx.compose.ui.graphics.lerp(
                                    Color(0x20FFFFFF),
                                    GlassHairlineWhite,
                                    enabledFactor
                                )
                            },
                            if (isPrimaryRed) {
                                androidx.compose.ui.graphics.lerp(Color(0x22FFFFFF), DeepRed, enabledFactor)
                            } else {
                                Color(0x33FFFFFF)
                            }
                        )
                    ),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = (1.2f + 0.35f * touchGlow).dp.toPx())
                )
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = 999.dp,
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
                horizontal = if (metrics.isCompactWidth) 12.dp else 20.dp,
                vertical = if (metrics.isCompactHeight) 10.dp else 14.dp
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
 * Recessed optical smoked-obsidian glass lens well for coordinate and parameter entry.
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
        pressedScale = 0.962f,
        pressedIconScale = 0.92f
    )
    val pressGlow = visualState.animatedHighlightFactor()

    // Subtle glass specular shimmer when preset or mode switch updates an inactive well's value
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

    val activeProgress by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 90 else 220),
        label = "WellActive"
    )
    val animatedElevation by animateDpAsState(
        targetValue = when {
            visualState.isPressedState -> 1.dp
            isActive -> 12.dp
            else -> 2.dp
        },
        animationSpec = if (reducedMotion) tween(80) else OscMotion.dpSpring(),
        label = "WellElevation"
    )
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
            .graphicsLayer {
                scaleX = visualState.containerScale
                scaleY = visualState.containerScale
            }
            .shadow(
                elevation = animatedElevation,
                shape = shape,
                ambientColor = AmoledBlack,
                spotColor = if (isActive) LiveRed.copy(alpha = 0.55f) else AmoledBlack
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xEB040406),
                        Color(0xDF09090D),
                        Color(0xD4101016)
                    )
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@drawBehind
                val r = 14.dp.toPx()

                val combinedGlow = maxOf(activeProgress, pressGlow * 0.75f, valueUpdateShimmer.value * 0.55f)
                if (combinedGlow > 0.01f) {
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LiveRed.copy(alpha = 0.24f * combinedGlow),
                                DeepRed.copy(alpha = 0.14f * combinedGlow),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.5f, h * (0.65f - 0.15f * pressGlow)),
                            radius = (maxOf(w, h) * 0.78f).coerceAtLeast(1f)
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                }

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            AmoledBlack.copy(alpha = 0.7f + 0.15f * pressGlow),
                            Color.Transparent,
                            HighlightWhite.copy(alpha = 0.05f + 0.08f * pressGlow)
                        )
                    ),
                    cornerRadius = CornerRadius(r, r)
                )

                val inset = min(10.dp.toPx(), w * 0.25f)
                if (w - inset > inset + 1f) {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                if (isActive) {
                                    LiveRed.copy(alpha = 0.85f + 0.15f * pressGlow)
                                } else {
                                    HighlightWhite.copy(alpha = 0.25f + 0.45f * pressGlow)
                                },
                                Color.Transparent
                            )
                        ),
                        start = Offset(inset, 1.dp.toPx()),
                        end = Offset(max(w - inset, inset + 1f), 1.dp.toPx()),
                        strokeWidth = (1f + 0.3f * pressGlow).dp.toPx()
                    )
                }

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (isActive) {
                            listOf(
                                HighlightWhite.copy(alpha = 0.55f + 0.25f * pressGlow),
                                LiveRed,
                                Crimson.copy(alpha = 0.65f)
                            )
                        } else {
                            listOf(
                                Color(0x22FFFFFF).copy(alpha = 0.14f + 0.35f * pressGlow),
                                LiveRed.copy(alpha = 0.10f + 0.32f * pressGlow),
                                Color(0x2EFFFFFF)
                            )
                        }
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = if (isActive) 1.35.dp.toPx() else (0.9f + 0.35f * pressGlow).dp.toPx())
                )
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
 * Compact touch-reactive optical glass chip/pill with >=48dp minimum touch target compliance,
 * spring compression/rebound, glass reflection bloom, and optional icon animation slot.
 */
@Composable
fun LiquidGlassPill(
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
        pressedScale = 0.935f,
        pressedIconScale = 0.86f
    )
    val pressGlow = visualState.animatedHighlightFactor()
    val selectedFactorRaw by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.microSpring(),
        label = "PillSelectedFactor"
    )
    val s = selectedFactorRaw.coerceIn(0f, 1f)
    val animatedElevation by animateDpAsState(
        targetValue = when {
            visualState.isPressedState -> 2.dp
            isSelected -> 10.dp
            else -> 0.dp
        },
        animationSpec = if (reducedMotion) tween(80) else OscMotion.dpSpring(),
        label = "PillElevation"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected || visualState.isPressedState) HighlightWhite else SecondaryText,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(180),
        label = "PillTextColor"
    )

    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = visualState.containerScale
                scaleY = visualState.containerScale
            }
            .clip(shape)
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = LiveRed),
                role = Role.Button,
                tapHapticType = HapticEventType.SELECTION,
                visualState = visualState,
                onLongClick = onLongClick,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .shadow(
                    elevation = animatedElevation,
                    shape = shape,
                    spotColor = LiveRed.copy(alpha = 0.6f * s)
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xB30F0F13),
                            Color(0xCC060608)
                        )
                    )
                )
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) return@drawBehind
                    val radius = h / 2f

                    if (s > 0.01f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xE64D0817).copy(alpha = 0.90f * s),
                                    Color(0xEB220209).copy(alpha = 0.92f * s)
                                )
                            ),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }

                    if (pressGlow > 0.01f) {
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HighlightWhite.copy(alpha = 0.22f * pressGlow),
                                    LiveRed.copy(alpha = 0.16f * pressGlow),
                                    Color.Transparent
                                ),
                                center = Offset(w * 0.5f, h * 0.3f),
                                radius = (w * 0.65f).coerceAtLeast(1f)
                            ),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }
                }
                .border(
                    width = (0.8f + 0.3f * s + 0.3f * pressGlow).dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = (0.20f + 0.40f * s + 0.25f * pressGlow).coerceIn(0f, 1f)),
                            androidx.compose.ui.graphics.lerp(Color(0x14FFFFFF), LiveRed, s)
                        )
                    ),
                    shape = shape
                )
                .liquidGlassPulseOverlay(
                    visualState = visualState,
                    cornerRadius = 999.dp,
                    pulseColor = LiveRed
                )
                .padding(
                    horizontal = if (metrics.isCompactWidth) 8.dp else 11.dp,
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
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Optical Status Capsule for READY / ERROR indicator with smooth animated color & dot transition.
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
    val dotScale by animateFloatAsState(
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
                    scaleX = dotScale
                    scaleY = dotScale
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

/**
 * Shared Circular Optical History Button with animated count badge and rewind tilt.
 */
@Composable
fun HeaderHistoryButton(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTagName: String = "history_button"
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.90f,
        pressedIconScale = 0.84f
    )
    val pressGlow = visualState.animatedHighlightFactor()
    val rewindTilt by animateFloatAsState(
        targetValue = if (visualState.isPressedState && !visualState.reducedMotion) -20f else 0f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "HistoryRewindTilt"
    )

    val btnSize = if (metrics.isCompactWidth) 40.dp else 44.dp

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = visualState.containerScale
                scaleY = visualState.containerScale
            }
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(btnSize)
                .shadow(
                    elevation = if (visualState.isPressedState) 2.dp else 8.dp,
                    shape = CircleShape,
                    spotColor = LiveRed.copy(alpha = 0.35f + 0.3f * pressGlow)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xD916161C), Color(0xEB070709))
                    )
                )
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) return@drawBehind
                    if (pressGlow > 0.01f) {
                        val r = (size.minDimension * 0.65f).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HighlightWhite.copy(alpha = 0.22f * pressGlow),
                                    LiveRed.copy(alpha = 0.22f * pressGlow),
                                    Color.Transparent
                                ),
                                radius = r
                            )
                        )
                    }
                }
                .border(
                    width = (0.9f + 0.35f * pressGlow).dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            HighlightWhite.copy(alpha = 0.45f + 0.35f * pressGlow),
                            Crimson.copy(alpha = 0.6f + 0.3f * pressGlow)
                        )
                    ),
                    shape = CircleShape
                )
                .liquidGlassPulseOverlay(
                    visualState = visualState,
                    cornerRadius = 999.dp,
                    pulseColor = LiveRed
                )
                .liquidGlassClickable(
                    interactionSource = visualState.interactionSource,
                    indication = ripple(color = LiveRed),
                    role = Role.Button,
                    tapHapticType = HapticEventType.TAP,
                    visualState = visualState,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = "Open Firing History ($count)",
                tint = HighlightWhite,
                modifier = Modifier
                    .size(if (metrics.isCompactWidth) 18.dp else 20.dp)
                    .graphicsLayer {
                        scaleX = visualState.iconScale
                        scaleY = visualState.iconScale
                        rotationZ = rewindTilt
                    }
            )
        }

        AnimatedVisibility(
            visible = count > 0,
            enter = OscMotion.badgeEnter(reducedMotion),
            exit = OscMotion.badgeExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 2.dp, end = 2.dp)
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
                    .border(0.8.dp, HighlightWhite.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = count,
                    transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                    label = "HistoryBadgeCount"
                ) { badgeCount ->
                    Text(
                        text = badgeCount.toString(),
                        style = OscTextStyles.NumericCompact,
                        fontSize = 9.sp,
                        color = HighlightWhite
                    )
                }
            }
        }
    }
}
