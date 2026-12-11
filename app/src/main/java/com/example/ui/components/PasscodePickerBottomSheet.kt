package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.domain.ValidPasscodes
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.haptics.liquidGlassJumpTransform
import com.example.ui.haptics.liquidGlassPulseOverlay
import com.example.ui.haptics.rememberVisualHapticState
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun PasscodePickerBottomSheet(
    isVisible: Boolean,
    currentPasscode: Int,
    onSelectPasscode: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sourceBoundsInRoot: Rect? = null
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val passcodes = remember { ValidPasscodes.LIST.distinct().sorted() }
    val gridState = rememberLazyGridState()

    val sheetTransition = updateTransition(targetState = isVisible, label = "PasscodeContainerTransform")
    // Hold as State<Float> without delegation so reading inside graphicsLayer / drawWithCache never recomposes!
    val morphProgressState = sheetTransition.animateFloat(
        transitionSpec = {
            if (reducedMotion) {
                tween(durationMillis = 90)
            } else if (targetState) {
                spring(dampingRatio = 0.84f, stiffness = 360f)
            } else {
                spring(dampingRatio = 0.88f, stiffness = 400f)
            }
        },
        label = "PasscodeSheetMorphProgress"
    ) { visible -> if (visible) 1f else 0f }

    val shouldRender by remember {
        derivedStateOf {
            isVisible ||
                sheetTransition.currentState ||
                sheetTransition.targetState ||
                morphProgressState.value > 0.005f
        }
    }

    BackHandler(enabled = isVisible) {
        onDismiss()
    }

    if (!shouldRender) return

    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val sheetShape = remember {
        RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onPlaced { coords ->
                overlayOriginInRoot = coords.positionInRoot()
            }
    ) {
        // Coordinated backdrop scrim — zero recomposition via drawBehind reading State
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val p = morphProgressState.value.coerceIn(0f, 1f)
                    if (p > 0.004f) {
                        drawRect(AmoledBlack.copy(alpha = 0.78f * p))
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        )

        val safeTopDp = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
        val minSheetH = minOf(120.dp, maxHeight)
        val availableSafeHeight = (maxHeight - safeTopDp - 6.dp).coerceAtLeast(minSheetH)
        val targetWidth = minOf(maxWidth, 600.dp)
        val targetLeft = ((maxWidth - targetWidth) / 2f).coerceAtLeast(0.dp)
        val targetHeight = (maxHeight * if (metrics.isCompactHeight) 0.90f else 0.75f)
            .coerceIn(minSheetH, availableSafeHeight)
        val targetTop = (maxHeight - targetHeight).coerceAtLeast(safeTopDp)

        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val targetLeftPx = with(density) { targetLeft.toPx() }
        val targetTopPx = with(density) { targetTop.toPx() }
        val targetWidthPx = with(density) { targetWidth.toPx() }.coerceAtLeast(1f)
        val targetHeightPx = with(density) { targetHeight.toPx() }.coerceAtLeast(1f)
        val targetCenterX = targetLeftPx + targetWidthPx * 0.5f
        val targetCenterY = targetTopPx + targetHeightPx * 0.5f

        val anchor = sourceBoundsInRoot
        val hasValidAnchor = !reducedMotion &&
            anchor != null &&
            anchor.width > 4f &&
            anchor.height > 4f

        val startLeftPx: Float
        val startTopPx: Float
        val startWidthPx: Float
        val startHeightPx: Float
        if (hasValidAnchor) {
            val validAnchor = anchor!!
            startLeftPx = (validAnchor.left - overlayOriginInRoot.x)
                .coerceIn(0f, (maxWidthPx - 40f).coerceAtLeast(0f))
            startTopPx = (validAnchor.top - overlayOriginInRoot.y)
                .coerceIn(0f, (maxHeightPx - 32f).coerceAtLeast(0f))
            startWidthPx = validAnchor.width.coerceAtLeast(with(density) { 48.dp.toPx() })
            startHeightPx = validAnchor.height.coerceAtLeast(with(density) { 32.dp.toPx() })
        } else if (reducedMotion) {
            startLeftPx = targetLeftPx
            startTopPx = targetTopPx
            startWidthPx = targetWidthPx
            startHeightPx = targetHeightPx
        } else {
            startWidthPx = (targetWidthPx * 0.78f).coerceAtLeast(with(density) { 120.dp.toPx() })
            startHeightPx = with(density) { 48.dp.toPx() }
            startLeftPx = targetLeftPx + (targetWidthPx - startWidthPx) * 0.5f
            startTopPx = (maxHeightPx - with(density) { 56.dp.toPx() }).coerceAtLeast(0f)
        }

        val startCenterX = startLeftPx + startWidthPx * 0.5f
        val startCenterY = startTopPx + startHeightPx * 0.5f
        val minScaleX = (startWidthPx / targetWidthPx).coerceIn(0.10f, 1f)
        val minScaleY = (startHeightPx / targetHeightPx).coerceIn(0.08f, 1f)

        // Single target-size layout transform driven cleanly by graphicsLayer — ZERO per-frame LazyGrid relayout!
        Box(
            modifier = Modifier
                .offset { IntOffset(targetLeftPx.roundToInt(), targetTopPx.roundToInt()) }
                .size(width = targetWidth, height = targetHeight)
                .testTag("passcode_drawer")
                .graphicsLayer {
                    val p = morphProgressState.value.coerceIn(0f, 1f)
                    if (!reducedMotion) {
                        scaleX = lerp(minScaleX, 1f, p)
                        scaleY = lerp(minScaleY, 1f, p)
                        translationX = lerp(startCenterX - targetCenterX, 0f, p)
                        translationY = lerp(startCenterY - targetCenterY, 0f, p)
                    }
                    alpha = if (reducedMotion) p else (p / 0.14f).coerceIn(0f, 1f)
                    shape = sheetShape
                    clip = true
                }
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) {
                        return@drawWithCache onDrawBehind {}
                    }
                    val topR = 28.dp.toPx()
                    val cr = CornerRadius(topR, topR)
                    val bgBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xF2120408),
                            Color(0xF8080204),
                            Color(0xFF000000)
                        )
                    )
                    val glowUnitBrush = Brush.radialGradient(
                        colors = listOf(
                            RootLightRed.copy(alpha = 0.16f),
                            LiveRed.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset.Zero,
                        radius = 1f
                    )
                    val glowR = (maxOf(w, h) * 0.65f).coerceAtLeast(1f)
                    val borderBrush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.56f),
                            RootLightRed.copy(alpha = 0.65f),
                            Color.Transparent
                        )
                    )
                    val borderStroke = Stroke(width = 1.2.dp.toPx())
                    onDrawBehind {
                        val p = morphProgressState.value.coerceIn(0f, 1f)
                        drawRoundRect(brush = bgBrush, cornerRadius = cr)
                        val glintX = w * (0.25f + 0.50f * p)
                        if (p > 0.01f) {
                            withTransform({
                                translate(left = glintX, top = h * 0.08f)
                                scale(scaleX = glowR, scaleY = glowR, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = glowUnitBrush,
                                    radius = 1f,
                                    center = Offset.Zero,
                                    alpha = p
                                )
                            }
                        }
                        drawRoundRect(brush = borderBrush, cornerRadius = cr, style = borderStroke)
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {} // Consume clicks inside transforming sheet
        ) {
            // Pill-stage key bridge smoothly faded out via graphicsLayer without recomposition
            if (hasValidAnchor) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            val p = morphProgressState.value.coerceIn(0f, 1f)
                            alpha = (1f - (p / 0.45f)).coerceIn(0f, 1f)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.VpnKey,
                        contentDescription = null,
                        tint = LiveRed,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "CODE $currentPasscode",
                        style = OscTextStyles.MicroLabel,
                        color = HighlightWhite
                    )
                }
            }

            // Full drawer body smoothly fading in as sheet opens
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = morphProgressState.value.coerceIn(0f, 1f)
                        alpha = if (reducedMotion) p else ((p - 0.16f) / 0.84f).coerceIn(0f, 1f)
                    }
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(
                        horizontal = if (metrics.isCompactWidth) 12.dp else 20.dp,
                        vertical = if (metrics.isCompactHeight) 10.dp else 16.dp
                    )
            ) {
                // Drag Handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(HighlightWhite.copy(alpha = 0.5f))
                )

                Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 8.dp else 14.dp))

                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        val keyRotation by animateFloatAsState(
                            targetValue = if (isVisible) 0f else -28f,
                            animationSpec = spring(
                                dampingRatio = 0.60f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "DrawerKeyUnlockTurn"
                        )
                        Box(
                            modifier = Modifier
                                .size(if (metrics.isCompactWidth) 30.dp else 36.dp)
                                .clip(CircleShape)
                                .background(Color(0x38FF1744))
                                .border(1.dp, LiveRed, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VpnKey,
                                contentDescription = null,
                                tint = HighlightWhite,
                                modifier = Modifier
                                    .size(if (metrics.isCompactWidth) 15.dp else 18.dp)
                                    .graphicsLayer {
                                        rotationZ = keyRotation
                                    }
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SELECT REDSTONE PASSCODE",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = if (metrics.isCompactWidth) 14.sp else MaterialTheme.typography.titleLarge.fontSize
                                ),
                                color = HighlightWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "222 VERIFIED ZERO-MISFIRE CODES",
                                style = OscTextStyles.MicroLabel,
                                fontSize = if (metrics.isVeryNarrowWidth) 8.5.sp else OscTextStyles.MicroLabel.fontSize,
                                color = LiveRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Unified Circular Optical Icon Button (zero-recomposition close spin)
                    LiquidCircularIconButton(
                        onClick = onDismiss,
                        diameter = 38.dp,
                        testTagName = "close_passcode_drawer"
                    ) { closeVisualState ->
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close passcodes drawer",
                            tint = HighlightWhite,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    scaleX = closeVisualState.iconScale
                                    scaleY = closeVisualState.iconScale
                                    rotationZ = if (closeVisualState.reducedMotion) {
                                        0f
                                    } else {
                                        18f * closeVisualState.highlightFactor.coerceIn(0f, 1f)
                                    }
                                }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 10.dp else 16.dp))

                // Adaptive Grid of Passcodes with preserved scroll state & stable keys
                if (passcodes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "NO PASSCODES AVAILABLE",
                            style = OscTextStyles.SectionTitle,
                            color = SecondaryText,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = if (metrics.isCompactWidth) 78.dp else 94.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (metrics.isCompactWidth) 8.dp else 10.dp),
                        verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeight) 8.dp else 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("passcode_grid")
                    ) {
                        items(passcodes, key = { it }) { code ->
                            val isSelected = code == currentPasscode
                            PasscodeCell(
                                passcode = code,
                                isSelected = isSelected,
                                onClick = {
                                    onSelectPasscode(code)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasscodeCell(
    passcode: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.93f,
        pressedIconScale = 0.86f,
        jumpHeightDp = 2.6f,
        jumpExpandScale = 1.032f
    )
    val selAnim = remember { Animatable(if (isSelected) 1f else 0f) }
    LaunchedEffect(isSelected, reducedMotion) {
        selAnim.animateTo(
            targetValue = if (isSelected) 1f else 0f,
            animationSpec = if (reducedMotion) tween(80) else OscMotion.microSpring()
        )
    }
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .clip(shape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) {
                    return@drawWithCache onDrawBehind {}
                }
                val r = 20.dp.toPx()
                val cr = CornerRadius(r, r)
                val restingFillBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xD918181F), Color(0xEB0C0C10))
                )
                val selectedFillBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xE659081B), Color(0xF22B020B))
                )
                val pressGlazeBrush = Brush.radialGradient(
                    colors = listOf(
                        RootLightRed.copy(alpha = 0.34f),
                        LiveRed.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.35f),
                    radius = (w * 0.72f).coerceAtLeast(1f)
                )
                val restingRimBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.20f),
                        ChromaticCyanEdge.copy(alpha = 0.14f),
                        Color(0x18FFFFFF)
                    )
                )
                val selectedRimBrush = Brush.verticalGradient(
                    colors = listOf(
                        RootLightRed.copy(alpha = 0.80f),
                        LiveRed,
                        Crimson
                    )
                )
                val pressedRimBrush = Brush.verticalGradient(
                    colors = listOf(
                        RootLightRed.copy(alpha = 0.88f),
                        LiveRed.copy(alpha = 0.68f)
                    )
                )
                val baseStrokePx = 0.85.dp.toPx()
                val activeStrokePx = 1.3.dp.toPx()

                onDrawBehind {
                    val sel = selAnim.value.coerceIn(0f, 1f)
                    val pressGlow = visualState.highlightFactor

                    drawRoundRect(brush = restingFillBrush, cornerRadius = cr)
                    if (sel > 0.01f) {
                        drawRoundRect(brush = selectedFillBrush, alpha = sel, cornerRadius = cr)
                    }
                    if (pressGlow > 0.01f) {
                        drawRoundRect(
                            brush = pressGlazeBrush,
                            alpha = pressGlow.coerceIn(0f, 1f),
                            cornerRadius = cr
                        )
                    }

                    val strokeWidth = baseStrokePx + (activeStrokePx - baseStrokePx) * maxOf(sel, pressGlow * 0.8f)
                    val stroke = Stroke(width = strokeWidth)
                    drawRoundRect(
                        brush = restingRimBrush,
                        alpha = 1f - sel * 0.7f,
                        cornerRadius = cr,
                        style = stroke
                    )
                    if (sel > 0.01f) {
                        drawRoundRect(brush = selectedRimBrush, alpha = sel, cornerRadius = cr, style = stroke)
                    }
                    if (pressGlow > 0.01f) {
                        drawRoundRect(
                            brush = pressedRimBrush,
                            alpha = (pressGlow * 0.82f).coerceIn(0f, 1f),
                            cornerRadius = cr,
                            style = stroke
                        )
                    }
                }
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = 20.dp,
                pulseColor = RootLightRed
            )
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = RootLightRed),
                role = Role.Button,
                tapHapticType = HapticEventType.SELECTION,
                visualState = visualState,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .graphicsLayer {
                    scaleX = visualState.iconScale
                    scaleY = visualState.iconScale
                }
        ) {
            AnimatedVisibility(
                visible = isSelected,
                enter = OscMotion.badgeEnter(reducedMotion),
                exit = OscMotion.badgeExit(reducedMotion)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = HighlightWhite,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
            }
            Text(
                text = passcode.toString(),
                style = OscTextStyles.NumericInput,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isSelected) HighlightWhite else Color(0xFFD0D0DC),
                textAlign = TextAlign.Center
            )
        }
    }
}
