package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.liquidGlassClickable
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
 * Touch-reactive Optical Glass Pill / Action Button (used for New Calculation, etc.)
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var touchPos by remember { mutableStateOf<Offset?>(null) }
    var btnSize by remember { mutableStateOf(IntSize.Zero) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "GlassBtnScale"
    )
    val touchGlow by animateFloatAsState(
        targetValue = if (isPressed && enabled) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "GlassBtnGlow"
    )
    val animatedTouch by animateOffsetAsState(
        targetValue = touchPos ?: Offset(btnSize.width * 0.5f, btnSize.height * 0.2f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "GlassBtnTouch"
    )

    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (metrics.isCompactHeight) 48.dp else 54.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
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
                elevation = if (enabled && isPrimaryRed) 18.dp else 8.dp,
                shape = shape,
                ambientColor = AmoledBlack,
                spotColor = if (enabled && isPrimaryRed) LiveRed.copy(alpha = 0.55f) else Crimson.copy(alpha = 0.2f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = when {
                        !enabled -> listOf(Color(0x99121216), Color(0xB309090B))
                        isPrimaryRed -> listOf(Color(0xE63D0612), Color(0xE61F0208), Color(0xF20D0104))
                        else -> listOf(Color(0xD918181D), Color(0xE60B0B0F))
                    }
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@drawBehind
                val radius = h / 2f

                if (enabled && isPrimaryRed) {
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LiveRed.copy(alpha = 0.26f + 0.22f * touchGlow),
                                Crimson.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = animatedTouch,
                            radius = (w * 0.55f).coerceAtLeast(1f)
                        ),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = if (enabled) 0.22f else 0.06f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = (h * 0.52f).coerceAtLeast(1f)
                    ),
                    cornerRadius = CornerRadius(radius, radius)
                )

                val spotRadius = (h * 1.4f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = if (enabled) 0.24f * touchGlow else 0f),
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
                            HighlightWhite.copy(alpha = if (enabled) 0.55f else 0.18f),
                            if (enabled && isPrimaryRed) LiveRed.copy(alpha = 0.78f) else GlassHairlineWhite,
                            if (enabled && isPrimaryRed) DeepRed else Color(0x33FFFFFF)
                        )
                    ),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
            .liquidGlassClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = if (isPrimaryRed) LiveRed else HighlightWhite),
                role = Role.Button,
                tapHapticType = HapticEventType.TAP,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(
                horizontal = if (metrics.isCompactWidth) 12.dp else 20.dp,
                vertical = if (metrics.isCompactHeight) 10.dp else 14.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(if (metrics.isCompactWidth) 6.dp else 8.dp))
            }
            Text(
                text = text,
                style = OscTextStyles.SectionTitle.copy(
                    fontSize = if (metrics.isCompactWidth) 11.5.sp else OscTextStyles.SectionTitle.fontSize
                ),
                color = if (enabled) HighlightWhite else MutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "WellScale"
    )
    val activeProgress by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(220),
        label = "WellActive"
    )
    val labelColor by animateColorAsState(
        targetValue = if (isActive) LiveRed else SecondaryText,
        animationSpec = tween(200),
        label = "WellLabelColor"
    )

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .heightIn(min = if (metrics.isCompactHeight) 50.dp else 58.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isActive) 12.dp else 2.dp,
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

                if (activeProgress > 0.01f) {
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LiveRed.copy(alpha = 0.24f * activeProgress),
                                DeepRed.copy(alpha = 0.14f * activeProgress),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.5f, h * 0.65f),
                            radius = (maxOf(w, h) * 0.78f).coerceAtLeast(1f)
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                }

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            AmoledBlack.copy(alpha = 0.7f),
                            Color.Transparent,
                            HighlightWhite.copy(alpha = 0.05f)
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
                                if (isActive) LiveRed.copy(alpha = 0.85f) else HighlightWhite.copy(alpha = 0.25f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(inset, 1.dp.toPx()),
                        end = Offset(max(w - inset, inset + 1f), 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (isActive) {
                            listOf(
                                HighlightWhite.copy(alpha = 0.55f),
                                LiveRed,
                                Crimson.copy(alpha = 0.65f)
                            )
                        } else {
                            listOf(
                                Color(0x22FFFFFF),
                                Color(0x14FFFFFF),
                                Color(0x2EFFFFFF)
                            )
                        }
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = if (isActive) 1.35.dp.toPx() else 0.9.dp.toPx())
                )
            }
            .liquidGlassClickable(
                interactionSource = interactionSource,
                indication = ripple(color = LiveRed),
                role = Role.Button,
                tapHapticType = HapticEventType.TAP,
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
                Text(
                    text = label,
                    style = OscTextStyles.MicroLabel,
                    fontSize = if (metrics.isVeryNarrowWidth) 8.sp else 9.5.sp,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (sublabel != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = sublabel,
                        style = OscTextStyles.MicroLabel,
                        fontSize = if (metrics.isVeryNarrowWidth) 7.5.sp else 8.5.sp,
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact touch-reactive optical glass chip/pill with >=48dp minimum touch target compliance.
 */
@Composable
fun LiquidGlassPill(
    label: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val metrics = LocalPopupMetrics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "PillScale"
    )

    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .liquidGlassClickable(
                interactionSource = interactionSource,
                indication = ripple(color = LiveRed),
                role = Role.Button,
                tapHapticType = HapticEventType.SELECTION,
                onLongClick = onLongClick,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .shadow(
                    elevation = if (isSelected) 10.dp else 0.dp,
                    shape = shape,
                    spotColor = LiveRed.copy(alpha = 0.6f)
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = if (isSelected) {
                            listOf(Color(0xE64D0817), Color(0xEB220209))
                        } else {
                            listOf(Color(0xB30F0F13), Color(0xCC060608))
                        }
                    )
                )
                .border(
                    width = if (isSelected) 1.1.dp else 0.8.dp,
                    brush = Brush.verticalGradient(
                        colors = if (isSelected) {
                            listOf(HighlightWhite.copy(alpha = 0.6f), LiveRed)
                        } else {
                            listOf(Color(0x33FFFFFF), Color(0x14FFFFFF))
                        }
                    ),
                    shape = shape
                )
                .padding(
                    horizontal = if (metrics.isCompactWidth) 8.dp else 11.dp,
                    vertical = 6.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = OscTextStyles.MicroLabel.copy(
                    fontSize = if (metrics.isVeryNarrowWidth) 9.5.sp else OscTextStyles.MicroLabel.fontSize
                ),
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) HighlightWhite else SecondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Optical Status Capsule for READY / ERROR indicator
 */
@Composable
fun StatusBadge(
    isValid: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (isValid) StatusReadyGreen else LiveRed
    val bg = if (isValid) StatusReadyBg else StatusErrorBg
    val text = if (isValid) "READY" else "ERROR"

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
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = OscTextStyles.MicroLabel,
            fontSize = 10.sp,
            color = HighlightWhite
        )
    }
}
