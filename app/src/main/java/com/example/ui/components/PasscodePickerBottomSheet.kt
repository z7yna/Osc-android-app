package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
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
    val passcodes = remember { ValidPasscodes.LIST.sorted() }

    val sheetTransition = updateTransition(targetState = isVisible, label = "PasscodeContainerTransform")
    val morphProgressRaw by sheetTransition.animateFloat(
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

    val shouldRender = isVisible ||
        sheetTransition.currentState ||
        sheetTransition.targetState ||
        morphProgressRaw > 0.005f

    BackHandler(enabled = isVisible) {
        onDismiss()
    }

    if (!shouldRender) return

    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onPlaced { coords ->
                overlayOriginInRoot = coords.positionInRoot()
            }
    ) {
        val p = morphProgressRaw.coerceIn(0f, 1f)
        val scrimAlpha = 0.78f * p

        // Coordinated backdrop scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AmoledBlack.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() }
        )

        val safeTopDp = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
        val availableSafeHeight = (maxHeight - safeTopDp - 8.dp).coerceAtLeast(180.dp)
        val targetWidth = minOf(maxWidth, 600.dp)
        val targetLeft = ((maxWidth - targetWidth) / 2f).coerceAtLeast(0.dp)
        val targetHeight = (maxHeight * if (metrics.isCompactHeight) 0.90f else 0.75f)
            .coerceIn(180.dp, availableSafeHeight)
        val targetTop = (maxHeight - targetHeight).coerceAtLeast(safeTopDp)

        // Derive starting geometry from triggering CODE pill bounds (or bottom-center fallback)
        val anchor = sourceBoundsInRoot
        val hasValidAnchor = !reducedMotion &&
            anchor != null &&
            anchor.width > 4f &&
            anchor.height > 4f

        val startLeft: androidx.compose.ui.unit.Dp
        val startTop: androidx.compose.ui.unit.Dp
        val startWidth: androidx.compose.ui.unit.Dp
        val startHeight: androidx.compose.ui.unit.Dp
        if (hasValidAnchor) {
            val validAnchor = anchor!!
            with(density) {
                val localLeftPx = (validAnchor.left - overlayOriginInRoot.x)
                    .coerceIn(0f, maxWidth.toPx() - 40f)
                val localTopPx = (validAnchor.top - overlayOriginInRoot.y)
                    .coerceIn(0f, maxHeight.toPx() - 32f)
                startLeft = localLeftPx.toDp()
                startTop = localTopPx.toDp()
                startWidth = validAnchor.width.coerceAtLeast(48f).toDp()
                startHeight = validAnchor.height.coerceAtLeast(32f).toDp()
            }
        } else if (reducedMotion) {
            startLeft = targetLeft
            startTop = targetTop
            startWidth = targetWidth
            startHeight = targetHeight
        } else {
            startWidth = (targetWidth * 0.78f).coerceAtLeast(120.dp)
            startHeight = 48.dp
            startLeft = targetLeft + (targetWidth - startWidth) / 2f
            startTop = (maxHeight - 56.dp).coerceAtLeast(0.dp)
        }

        val currentLeft = lerp(startLeft, targetLeft, p)
        val currentTop = lerp(startTop, targetTop, p)
        val currentWidth = lerp(startWidth, targetWidth, p).coerceAtLeast(32.dp)
        val currentHeight = lerp(startHeight, targetHeight, p).coerceAtLeast(32.dp)

        val topCorner = if (reducedMotion) 28.dp else lerp(22.dp, 28.dp, p)
        val bottomCorner = if (reducedMotion) 0.dp else lerp(22.dp, 0.dp, p)
        val sheetShape = RoundedCornerShape(
            topStart = topCorner,
            topEnd = topCorner,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner
        )
        val contentAlpha = if (reducedMotion) p else ((p - 0.16f) / 0.84f).coerceIn(0f, 1f)
        val anchorKeyAlpha = if (reducedMotion || !hasValidAnchor) 0f else (1f - (p / 0.45f)).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .offset {
                    with(density) {
                        IntOffset(currentLeft.toPx().roundToInt(), currentTop.toPx().roundToInt())
                    }
                }
                .size(width = currentWidth, height = currentHeight)
                .testTag("passcode_drawer")
                .shadow(
                    elevation = (8f + 32f * p).dp,
                    shape = sheetShape,
                    ambientColor = AmoledBlack,
                    spotColor = LiveRed.copy(alpha = 0.7f * p)
                )
                .clip(sheetShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xF2120408),
                            Color(0xF8080204),
                            Color(0xFF000000)
                        )
                    )
                )
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) return@drawBehind
                    val glintX = w * (0.25f + 0.50f * p)
                    val glowR = (maxOf(w, h) * 0.65f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LiveRed.copy(alpha = 0.14f * p),
                                HighlightWhite.copy(alpha = 0.05f * p),
                                Color.Transparent
                            ),
                            center = Offset(glintX, h * 0.08f),
                            radius = glowR
                        ),
                        radius = glowR,
                        center = Offset(glintX, h * 0.08f)
                    )
                }
                .border(
                    width = 1.2.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.6f),
                            LiveRed.copy(alpha = 0.7f),
                            if (p < 0.85f) LiveRed.copy(alpha = 0.45f * (1f - p)) else Color.Transparent
                        )
                    ),
                    shape = sheetShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {} // Consume clicks inside transforming sheet
        ) {
            // Pill-stage key bridge shown at start/end of container morph
            if (anchorKeyAlpha > 0.02f) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer { alpha = anchorKeyAlpha },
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

            // Full drawer body smoothly fading & scaling in as container reaches full width
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = contentAlpha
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

                    // Close Button (>=48dp touch target) with glass compression, jump & icon turn
                    val closeVisualState = rememberVisualHapticState(
                        pressedScale = 0.88f,
                        pressedIconScale = 0.84f,
                        jumpHeightDp = 3.0f,
                        jumpExpandScale = 1.040f
                    )
                    val closeRotationState = animateFloatAsState(
                        targetValue = if (closeVisualState.isPressedState && !closeVisualState.reducedMotion) 18f else 0f,
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium),
                        label = "DrawerCloseRotation"
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .liquidGlassJumpTransform(closeVisualState)
                            .clip(CircleShape)
                            .drawBehind {
                                val closeGlow = closeVisualState.highlightFactor
                                drawCircle(
                                    color = Color(0x22FFFFFF).copy(alpha = (0.14f + 0.16f * closeGlow).coerceIn(0f, 1f))
                                )
                                drawCircle(
                                    brush = Brush.linearGradient(
                                        listOf(
                                            HighlightWhite.copy(alpha = (0.34f + 0.36f * closeGlow).coerceIn(0f, 1f)),
                                            ChromaticCyanEdge.copy(alpha = 0.22f),
                                            LiveRed.copy(alpha = (0.30f + 0.38f * closeGlow).coerceIn(0f, 1f))
                                        )
                                    ),
                                    style = Stroke(width = (1f + 0.35f * closeGlow).dp.toPx())
                                )
                            }
                            .liquidGlassPulseOverlay(
                                visualState = closeVisualState,
                                cornerRadius = 999.dp,
                                pulseColor = HighlightWhite
                            )
                            .testTag("close_passcode_drawer")
                            .liquidGlassClickable(
                                interactionSource = closeVisualState.interactionSource,
                                indication = ripple(color = HighlightWhite),
                                role = Role.Button,
                                tapHapticType = HapticEventType.TAP,
                                visualState = closeVisualState,
                                onClick = onDismiss
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close passcodes drawer",
                            tint = HighlightWhite,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = closeVisualState.iconScale
                                    scaleY = closeVisualState.iconScale
                                    rotationZ = closeRotationState.value
                                }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 10.dp else 16.dp))

                // Adaptive Grid of Passcodes with stable item keys
                LazyVerticalGrid(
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
    val selFactorRaw by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = if (reducedMotion) tween(80) else OscMotion.microSpring(),
        label = "PasscodeCellSelection"
    )
    val sel = selFactorRaw.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        androidx.compose.ui.graphics.lerp(Color(0xD918181F), Color(0xE659081B), sel),
                        androidx.compose.ui.graphics.lerp(Color(0xEB0C0C10), Color(0xF22B020B), sel)
                    )
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@drawBehind
                val r = 16.dp.toPx()
                val pressGlow = visualState.highlightFactor
                if (pressGlow > 0.01f) {
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                HighlightWhite.copy(alpha = (0.24f * pressGlow).coerceIn(0f, 1f)),
                                LiveRed.copy(alpha = (0.18f * pressGlow).coerceIn(0f, 1f)),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.5f, h * 0.3f),
                            radius = (w * 0.7f).coerceAtLeast(1f)
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = (0.20f + 0.55f * sel + 0.20f * pressGlow).coerceIn(0f, 1f)),
                            ChromaticCyanEdge.copy(alpha = (0.14f + 0.16f * pressGlow).coerceIn(0f, 1f)),
                            androidx.compose.ui.graphics.lerp(Color(0x18FFFFFF), LiveRed, sel)
                        )
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = (0.85f + 0.5f * sel + 0.35f * pressGlow).dp.toPx())
                )
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = 16.dp,
                pulseColor = LiveRed
            )
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = LiveRed),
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
                color = if (isSelected || visualState.isPressedState) HighlightWhite else SecondaryText,
                textAlign = TextAlign.Center
            )
        }
    }
}
