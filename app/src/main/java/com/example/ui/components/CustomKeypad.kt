package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.haptics.liquidGlassJumpTransform
import com.example.ui.haptics.liquidGlassPulseOverlay
import com.example.ui.haptics.rememberVisualHapticState
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class ActiveField(val label: String, val allowsNegative: Boolean, val allowsDecimal: Boolean) {
    ORIGIN_X("Origin X", true, true),
    ORIGIN_Y("Origin Y", true, true),
    ORIGIN_Z("Origin Z", true, true),
    TARGET_X("Target X", true, true),
    TARGET_Y("Target Y", true, true),
    TARGET_Z("Target Z", true, true),
    PASSCODE("Passcode", false, false),
    NUKE_SIZE("Nuke Size", false, false),
    STAB_DEPTH("Stab Depth", false, false),
    MAGAZINE_SLOT("Magazine Slot", false, false)
}

@Composable
fun CustomKeypad(
    activeField: ActiveField?,
    currentValue: String,
    onDigitPress: (String) -> Unit,
    onToggleSign: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onPreviousField: () -> Unit,
    onNextField: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isVisible: Boolean = activeField != null,
    anchorCenterXFraction: Float? = null
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val pivotX = (anchorCenterXFraction ?: 0.5f).coerceIn(0.12f, 0.88f)

    // Retain last active field & value during exit transition so AnimatedVisibility glides out smoothly
    var retainedField by remember { mutableStateOf(activeField) }
    var retainedValue by remember { mutableStateOf(currentValue) }
    if (activeField != null) {
        retainedField = activeField
        retainedValue = currentValue
    }

    var traySize by remember { mutableStateOf(IntSize.Zero) }
    var trayPointer by remember { mutableStateOf<Offset?>(null) }
    var isTrayTouched by remember { mutableStateOf(false) }

    val restingSpot = remember(traySize) {
        Offset(traySize.width * 0.5f, traySize.height * 0.12f)
    }
    val animatedTrayTouchState = animateOffsetAsState(
        targetValue = trayPointer ?: restingSpot,
        animationSpec = if (reducedMotion) {
            tween(80)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (isTrayTouched) Spring.StiffnessMedium else Spring.StiffnessLow
            )
        },
        label = "KeypadTrayTouch"
    )
    val trayGlowState = animateFloatAsState(
        targetValue = if (isTrayTouched) 1f else 0f,
        animationSpec = if (reducedMotion) tween(80) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "KeypadTrayGlow"
    )

    // Brief optical flash in the readout capsule whenever the active field switches
    val fieldSwitchPulse = remember { Animatable(0f) }
    LaunchedEffect(activeField) {
        if (activeField != null && !reducedMotion) {
            fieldSwitchPulse.snapTo(1f)
            fieldSwitchPulse.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
        }
    }

    val isTrayShowing = isVisible && retainedField != null
    val horizonPhaseState: State<Float>
    val liveDotPulseState: State<Float>
    if (!isTrayShowing || reducedMotion) {
        horizonPhaseState = remember { mutableFloatStateOf(0f) }
        liveDotPulseState = remember { mutableFloatStateOf(0.85f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "KeypadOptics")
        horizonPhaseState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(7000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "KeypadHorizon"
        )
        liveDotPulseState = infiniteTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "KeypadLiveDot"
        )
    }

    AnimatedVisibility(
        visible = isVisible && retainedField != null,
        enter = OscMotion.keypadEnter(reducedMotion) + if (reducedMotion) {
            androidx.compose.animation.EnterTransition.None
        } else {
            scaleIn(
                initialScale = 0.92f,
                transformOrigin = TransformOrigin(pivotX, 1f),
                animationSpec = OscMotion.sheetScaleSpring()
            )
        },
        exit = OscMotion.keypadExit(reducedMotion) + if (reducedMotion) {
            androidx.compose.animation.ExitTransition.None
        } else {
            scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(pivotX, 1f),
                animationSpec = OscMotion.sheetScaleSpring()
            )
        },
        modifier = modifier
    ) {
        val displayField = retainedField ?: return@AnimatedVisibility
        val displayValue = retainedValue

        val trayShape = remember { RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp) }
        val rowHeight = when {
            metrics.isVeryCompactHeight -> 34.dp
            metrics.isCompactHeight -> 40.dp
            else -> 50.dp
        }
        val spacing = if (metrics.isCompactHeight) 5.dp else 8.dp
        val verticalPad = if (metrics.isCompactHeight) 8.dp else 12.dp
        val horizontalPad = if (metrics.isCompactWidth) 10.dp else 14.dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .heightIn(max = (metrics.maxHeight * 0.58f).coerceAtLeast(160.dp))
                .onSizeChanged { traySize = it }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val active = event.changes.firstOrNull { it.pressed }
                            if (active != null) {
                                trayPointer = active.position
                                isTrayTouched = true
                            } else {
                                isTrayTouched = false
                                trayPointer = null
                            }
                        }
                    }
                }
                .shadow(
                    elevation = 32.dp,
                    shape = trayShape,
                    ambientColor = AmoledBlack,
                    spotColor = LiveRed.copy(alpha = 0.60f)
                )
                .clip(trayShape)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) {
                        return@drawWithCache onDrawBehind {}
                    }
                    val cr = CornerRadius(26.dp.toPx(), 26.dp.toPx())
                    val trayFillBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xEE0C0C11),
                            Color(0xF7040406),
                            Color(0xFC000000)
                        )
                    )
                    val trayTouchUnitBrush = Brush.radialGradient(
                        colors = listOf(
                            RootLightRed.copy(alpha = 0.28f),
                            LiveRed.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset.Zero,
                        radius = 1f
                    )
                    val trayRadius = (w * 0.68f).coerceAtLeast(1f)
                    val inset = min(24.dp.toPx(), w * 0.2f)
                    val glintEndX = max(w - inset, inset + 1f)
                    val chromaticLineY = 2.5.dp.toPx()
                    val glintY = 1.2.dp.toPx()
                    val chromaticLineStroke = 1.1.dp.toPx()
                    val glintLineStroke = 1.8.dp.toPx()
                    val chromaticLineBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            ChromaticCyanEdge.copy(alpha = 0.36f),
                            RootLightRed.copy(alpha = 0.44f),
                            Color.Transparent
                        ),
                        startX = inset,
                        endX = glintEndX
                    )
                    val glintHalf = (w * 0.45f).coerceAtLeast(1f)
                    val centeredGlintBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Crimson.copy(alpha = 0.58f),
                            HighlightWhite.copy(alpha = 0.85f),
                            RootLightRed.copy(alpha = 0.90f),
                            HighlightWhite.copy(alpha = 0.72f),
                            Color.Transparent
                        ),
                        startX = -glintHalf,
                        endX = glintHalf
                    )
                    val sideTop = min(24.dp.toPx(), h * 0.3f)
                    val sideBrush = Brush.verticalGradient(
                        listOf(HighlightWhite.copy(alpha = 0.30f), LiveRed.copy(alpha = 0.38f), Color.Transparent),
                        startY = sideTop,
                        endY = h
                    )
                    val borderBrush = Brush.verticalGradient(
                        colors = listOf(
                            HighlightWhite.copy(alpha = 0.44f),
                            LiveRed.copy(alpha = 0.52f),
                            Color.Transparent
                        )
                    )
                    val borderStroke = Stroke(width = 1.dp.toPx())
                    val oneDp = 1.dp.toPx()

                    onDrawBehind {
                        drawRoundRect(brush = trayFillBrush, cornerRadius = cr)

                        val animatedTrayTouch = animatedTrayTouchState.value
                        val trayGlow = trayGlowState.value
                        val horizonPhase = horizonPhaseState.value

                        val touchAlpha = (0.48f + 0.52f * trayGlow).coerceIn(0f, 1f)
                        withTransform({
                            translate(left = animatedTrayTouch.x, top = animatedTrayTouch.y)
                            scale(scaleX = trayRadius, scaleY = trayRadius, pivot = Offset.Zero)
                        }) {
                            drawCircle(
                                brush = trayTouchUnitBrush,
                                radius = 1f,
                                center = Offset.Zero,
                                alpha = touchAlpha
                            )
                        }

                        if (glintEndX > inset + 1f) {
                            drawLine(
                                brush = chromaticLineBrush,
                                alpha = (0.85f + 0.15f * trayGlow).coerceIn(0f, 1f),
                                start = Offset(inset, chromaticLineY),
                                end = Offset(glintEndX, chromaticLineY),
                                strokeWidth = chromaticLineStroke
                            )

                            val shimmerX = w * (0.5f + 0.34f * sin(horizonPhase))
                            val glintCenterX = if (isTrayTouched) animatedTrayTouch.x else shimmerX
                            withTransform({
                                translate(left = glintCenterX, top = 0f)
                            }) {
                                drawLine(
                                    brush = centeredGlintBrush,
                                    alpha = (0.85f + 0.15f * trayGlow).coerceIn(0f, 1f),
                                    start = Offset(inset - glintCenterX, glintY),
                                    end = Offset(glintEndX - glintCenterX, glintY),
                                    strokeWidth = glintLineStroke
                                )
                            }
                        }

                        if (h > sideTop + 1f) {
                            drawLine(
                                brush = sideBrush,
                                start = Offset(oneDp, sideTop),
                                end = Offset(oneDp, h),
                                strokeWidth = oneDp
                            )
                            drawLine(
                                brush = sideBrush,
                                start = Offset(w - oneDp, sideTop),
                                end = Offset(w - oneDp, h),
                                strokeWidth = oneDp
                            )
                        }

                        drawRoundRect(brush = borderBrush, cornerRadius = cr, style = borderStroke)
                    }
                }
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = horizontalPad, vertical = verticalPad)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Sleek Top Drag / Optical Handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = if (metrics.isCompactHeight) 6.dp else 10.dp)
                        .width(42.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0x33FFFFFF),
                                    HighlightWhite.copy(alpha = 0.7f),
                                    RootLightRed.copy(alpha = 0.75f),
                                    Color(0x33FFFFFF)
                                )
                            )
                        )
                )

                // Recessed Obsidian Header Readout Capsule + Navigation Controls (zero-recomposition flash)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (metrics.isCompactHeight) 8.dp else 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .drawWithCache {
                                val cr = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                                val baseStroke = Stroke(width = 0.8.dp.toPx())
                                val flashStroke = Stroke(width = 1.25.dp.toPx())
                                onDrawBehind {
                                    val flash = fieldSwitchPulse.value.coerceIn(0f, 1f)
                                    drawRoundRect(color = Color(0xCC030305), cornerRadius = cr)
                                    if (flash > 0.01f) {
                                        drawRoundRect(
                                            color = Color(0xD91A040A),
                                            alpha = flash * 0.65f,
                                            cornerRadius = cr
                                        )
                                    }
                                    drawRoundRect(
                                        color = colorLerp(
                                            Color(0x26FFFFFF),
                                            RootLightRed.copy(alpha = 0.78f),
                                            flash
                                        ),
                                        cornerRadius = cr,
                                        style = if (flash > 0.1f) flashStroke else baseStroke
                                    )
                                }
                            }
                            .padding(
                                horizontal = if (metrics.isCompactWidth) 8.dp else 12.dp,
                                vertical = if (metrics.isCompactHeight) 5.dp else 7.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .graphicsLayer { alpha = liveDotPulseState.value }
                                .background(LiveRed, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            AnimatedContent(
                                targetState = displayField.label.uppercase(),
                                transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                                label = "KeypadFieldLabel"
                            ) { labelText ->
                                Text(
                                    text = labelText,
                                    style = OscTextStyles.MicroLabel,
                                    fontSize = if (metrics.isVeryNarrowWidth) 8.sp else 9.sp,
                                    color = LiveRed,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = if (displayValue.isEmpty()) "0" else displayValue,
                                style = OscTextStyles.NumericHero,
                                fontSize = if (metrics.isCompactHeight) 16.sp else 20.sp,
                                color = HighlightWhite,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiquidKeySmall(
                            modifier = Modifier.testTag("keypad_prev_field"),
                            onClick = onPreviousField
                        ) {
                            val vh = LocalVisualHapticState.current
                            val arrowOffset = remember { Animatable(0f) }
                            val isPressed = vh?.isPressedState == true
                            LaunchedEffect(isPressed, vh?.reducedMotion) {
                                if (vh?.reducedMotion == true) {
                                    arrowOffset.snapTo(0f)
                                } else {
                                    arrowOffset.animateTo(
                                        targetValue = if (isPressed) -2.2f else 0f,
                                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Previous Field",
                                tint = HighlightWhite,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer {
                                        val s = vh?.iconScale ?: 1f
                                        scaleX = s
                                        scaleY = s
                                        translationY = arrowOffset.value.dp.toPx()
                                    }
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        LiquidKeySmall(
                            modifier = Modifier.testTag("keypad_next_field"),
                            onClick = onNextField
                        ) {
                            val vh = LocalVisualHapticState.current
                            val arrowOffset = remember { Animatable(0f) }
                            val isPressed = vh?.isPressedState == true
                            LaunchedEffect(isPressed, vh?.reducedMotion) {
                                if (vh?.reducedMotion == true) {
                                    arrowOffset.snapTo(0f)
                                } else {
                                    arrowOffset.animateTo(
                                        targetValue = if (isPressed) 2.2f else 0f,
                                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Next Field",
                                tint = HighlightWhite,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer {
                                        val s = vh?.iconScale ?: 1f
                                        scaleX = s
                                        scaleY = s
                                        translationY = arrowOffset.value.dp.toPx()
                                    }
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        LiquidDoneButton(onClick = onDismiss)
                    }
                }

                // Row 1: 1, 2, 3, +/-
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    LiquidNumKey("1", Modifier.weight(1f).height(rowHeight).testTag("keypad_1")) {
                        onDigitPress("1")
                    }
                    LiquidNumKey("2", Modifier.weight(1f).height(rowHeight).testTag("keypad_2")) {
                        onDigitPress("2")
                    }
                    LiquidNumKey("3", Modifier.weight(1f).height(rowHeight).testTag("keypad_3")) {
                        onDigitPress("3")
                    }
                    LiquidNumKey(
                        text = "+ / −",
                        modifier = Modifier.weight(1f).height(rowHeight).testTag("keypad_sign"),
                        isAction = true,
                        enabled = displayField.allowsNegative
                    ) {
                        onToggleSign()
                    }
                }

                Spacer(modifier = Modifier.height(spacing))

                // Row 2: 4, 5, 6, Backspace
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    LiquidNumKey("4", Modifier.weight(1f).height(rowHeight).testTag("keypad_4")) {
                        onDigitPress("4")
                    }
                    LiquidNumKey("5", Modifier.weight(1f).height(rowHeight).testTag("keypad_5")) {
                        onDigitPress("5")
                    }
                    LiquidNumKey("6", Modifier.weight(1f).height(rowHeight).testTag("keypad_6")) {
                        onDigitPress("6")
                    }
                    LiquidIconKey(
                        icon = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        modifier = Modifier.weight(1f).height(rowHeight).testTag("keypad_backspace"),
                        isAction = true
                    ) {
                        onBackspace()
                    }
                }

                Spacer(modifier = Modifier.height(spacing))

                // Row 3: 7, 8, 9, CLR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    LiquidNumKey("7", Modifier.weight(1f).height(rowHeight).testTag("keypad_7")) {
                        onDigitPress("7")
                    }
                    LiquidNumKey("8", Modifier.weight(1f).height(rowHeight).testTag("keypad_8")) {
                        onDigitPress("8")
                    }
                    LiquidNumKey("9", Modifier.weight(1f).height(rowHeight).testTag("keypad_9")) {
                        onDigitPress("9")
                    }
                    LiquidNumKey(
                        text = "CLR",
                        modifier = Modifier.weight(1f).height(rowHeight).testTag("keypad_clear"),
                        isAction = true
                    ) {
                        onClear()
                    }
                }

                Spacer(modifier = Modifier.height(spacing))

                // Row 4: ., 0, 00, ±16
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    LiquidNumKey(
                        text = ".",
                        modifier = Modifier.weight(1f).height(rowHeight).testTag("keypad_dot"),
                        enabled = displayField.allowsDecimal
                    ) {
                        onDigitPress(".")
                    }
                    LiquidNumKey("0", Modifier.weight(1f).height(rowHeight).testTag("keypad_0")) {
                        onDigitPress("0")
                    }
                    LiquidNumKey("00", Modifier.weight(1f).height(rowHeight).testTag("keypad_00")) {
                        onDigitPress("00")
                    }
                    LiquidNumKey(
                        text = "±16",
                        modifier = Modifier.weight(1f).height(rowHeight).testTag("keypad_snap16"),
                        isAction = true
                    ) {
                        val num = displayValue.toIntOrNull() ?: 0
                        val rounded = if (num % 16 == 0) num + 16 else Math.round(num / 16.0f) * 16
                        onClear()
                        onDigitPress(rounded.toString())
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidDoneButton(onClick: () -> Unit) {
    val metrics = LocalPopupMetrics.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.91f,
        pressedIconScale = 0.85f,
        jumpHeightDp = 2.8f,
        jumpExpandScale = 1.032f
    )
    val cornerDp = 12.dp
    val shape = RoundedCornerShape(cornerDp)

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .testTag("keypad_done")
            .clip(shape)
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = RootLightRed),
                role = Role.Button,
                tapHapticType = HapticEventType.KEY_TAP,
                visualState = visualState,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .shadow(
                    elevation = 4.dp,
                    shape = shape,
                    spotColor = LiveRed.copy(alpha = 0.50f)
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xEB66091E), Color(0xF22B020B))
                    )
                )
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (w <= 1f || h <= 1f) {
                        return@drawWithCache onDrawBehind {}
                    }
                    val r = cornerDp.toPx()
                    val cr = CornerRadius(r, r)
                    val inset = min(10.dp.toPx(), w * 0.25f)
                    val glintY = 1.dp.toPx()
                    val glintEnd = max(w - inset, inset + 1f)
                    val glintBrush = Brush.horizontalGradient(
                        listOf(Color.Transparent, HighlightWhite.copy(alpha = 0.82f), Color.Transparent)
                    )
                    val restingRimBrush = Brush.verticalGradient(
                        colors = listOf(HighlightWhite.copy(alpha = 0.62f), LiveRed)
                    )
                    val activeRimBrush = Brush.verticalGradient(
                        colors = listOf(RootLightRed.copy(alpha = 0.92f), LiveRed)
                    )
                    val restingStroke = Stroke(width = 1.dp.toPx())
                    val activeStroke = Stroke(width = 1.35.dp.toPx())
                    val baseGlintPx = 1.dp.toPx()
                    val extraGlintPx = 0.4.dp.toPx()

                    onDrawBehind {
                        val glow = visualState.highlightFactor
                        if (w - inset > inset + 1f) {
                            drawLine(
                                brush = glintBrush,
                                alpha = (0.78f + 0.22f * glow).coerceIn(0f, 1f),
                                start = Offset(inset, glintY),
                                end = Offset(glintEnd, glintY),
                                strokeWidth = baseGlintPx + extraGlintPx * glow
                            )
                        }
                        drawRoundRect(
                            brush = restingRimBrush,
                            alpha = 1f - glow * 0.5f,
                            cornerRadius = cr,
                            style = restingStroke
                        )
                        if (glow > 0.01f) {
                            drawRoundRect(
                                brush = activeRimBrush,
                                alpha = glow.coerceIn(0f, 1f),
                                cornerRadius = cr,
                                style = activeStroke
                            )
                        }
                    }
                }
                .liquidGlassPulseOverlay(
                    visualState = visualState,
                    cornerRadius = cornerDp,
                    pulseColor = RootLightRed
                )
                .padding(horizontal = if (metrics.isVeryNarrowWidth) 9.dp else 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Done",
                    tint = HighlightWhite,
                    modifier = Modifier
                        .size(14.dp)
                        .graphicsLayer {
                            scaleX = visualState.iconScale
                            scaleY = visualState.iconScale
                        }
                )
                if (!metrics.isVeryNarrowWidth) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "DONE",
                        style = OscTextStyles.MicroLabel,
                        color = HighlightWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidNumKey(
    text: String,
    modifier: Modifier = Modifier,
    isAction: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.90f,
        pressedIconScale = 0.87f,
        jumpHeightDp = 2.6f,
        jumpExpandScale = 1.032f,
        enabled = enabled
    )
    val enabledAnim = remember { Animatable(if (enabled) 1f else 0f) }
    LaunchedEffect(enabled, reducedMotion) {
        enabledAnim.animateTo(
            targetValue = if (enabled) 1f else 0f,
            animationSpec = if (reducedMotion) tween(80) else tween(180, easing = FastOutSlowInEasing)
        )
    }

    val textColor by animateColorAsState(
        targetValue = if (enabled) {
            if (isAction) LiveRed else HighlightWhite
        } else {
            MutedText.copy(alpha = 0.42f)
        },
        animationSpec = if (reducedMotion) tween(80) else tween(180, easing = FastOutSlowInEasing),
        label = "NumKeyTextColor"
    )

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .liquidGlassJumpTransform(visualState)
            .clip(shape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) {
                    return@drawWithCache onDrawBehind {}
                }
                val r = 14.dp.toPx()
                val cr = CornerRadius(r, r)
                val disabledFillBrush = Brush.verticalGradient(
                    colors = listOf(Color(0x3D09090B), Color(0x55040406), Color(0x55040406))
                )
                val activeFillBrush = Brush.verticalGradient(
                    colors = if (isAction) {
                        listOf(Color(0xE628050E), Color(0xEE130206), Color(0xF5070103))
                    } else {
                        listOf(Color(0xD91A1A22), Color(0xE60D0D12), Color(0xF0050507))
                    }
                )
                val topGlintBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.22f),
                        HighlightWhite.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = (h * 0.50f).coerceAtLeast(1f)
                )
                val bottomDepthBrush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, AmoledBlack.copy(alpha = 0.65f)),
                    startY = (h * 0.55f).coerceAtMost(h - 1f),
                    endY = h
                )
                val keySpotCenter = Offset(w * 0.5f, h * 0.45f)
                val keySpotRadius = (w * 0.68f).coerceAtLeast(1f)
                val touchSpotBrush = Brush.radialGradient(
                    colors = listOf(
                        (if (isAction) LiveRed else RootLightRed).copy(alpha = 0.36f),
                        LiveRed.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = keySpotCenter,
                    radius = keySpotRadius
                )
                val inset = min(10.dp.toPx(), w * 0.25f)
                val glintY = 1.dp.toPx()
                val glintEnd = max(w - inset, inset + 1f)
                val lineGlintBrush = Brush.horizontalGradient(
                    listOf(Color.Transparent, HighlightWhite.copy(alpha = 0.72f), Color.Transparent)
                )
                val restingRimBrush = Brush.linearGradient(
                    colors = if (isAction) {
                        listOf(HighlightWhite.copy(alpha = 0.42f), LiveRed.copy(alpha = 0.78f), DeepRed)
                    } else {
                        listOf(
                            HighlightWhite.copy(alpha = 0.34f),
                            ChromaticCyanEdge.copy(alpha = 0.22f),
                            Crimson.copy(alpha = 0.30f)
                        )
                    }
                )
                val activeRimBrush = Brush.linearGradient(
                    colors = if (isAction) {
                        listOf(RootLightRed.copy(alpha = 0.88f), LiveRed, DeepRed)
                    } else {
                        listOf(
                            RootLightRed.copy(alpha = 0.84f),
                            ChromaticCyanEdge.copy(alpha = 0.34f),
                            LiveRed.copy(alpha = 0.68f)
                        )
                    }
                )
                val restingStroke = Stroke(width = 0.9.dp.toPx())
                val activeStroke = Stroke(width = 1.25.dp.toPx())
                val lineStrokePx = 1.dp.toPx()

                onDrawBehind {
                    val enabledFactor = enabledAnim.value.coerceIn(0f, 1f)
                    val glow = if (enabled) visualState.highlightFactor else 0f

                    drawRoundRect(brush = disabledFillBrush, cornerRadius = cr)
                    if (enabledFactor > 0.01f) {
                        drawRoundRect(brush = activeFillBrush, alpha = enabledFactor, cornerRadius = cr)
                    }

                    if (enabledFactor > 0.02f) {
                        drawRoundRect(
                            brush = topGlintBrush,
                            alpha = (0.72f * enabledFactor + 0.22f * glow * enabledFactor).coerceIn(0f, 1f),
                            cornerRadius = cr
                        )
                        drawRoundRect(
                            brush = bottomDepthBrush,
                            cornerRadius = cr
                        )
                        if (glow > 0.01f) {
                            drawCircle(
                                brush = touchSpotBrush,
                                alpha = glow.coerceIn(0f, 1f),
                                radius = keySpotRadius,
                                center = keySpotCenter
                            )
                        }
                        if (w - inset > inset + 1f) {
                            drawLine(
                                brush = lineGlintBrush,
                                alpha = (0.68f + 0.24f * glow).coerceIn(0f, 1f),
                                start = Offset(inset, glintY),
                                end = Offset(glintEnd, glintY),
                                strokeWidth = lineStrokePx + 0.3.dp.toPx() * glow
                            )
                        }
                        drawRoundRect(
                            brush = restingRimBrush,
                            alpha = (1f - glow * 0.60f).coerceIn(0f, 1f),
                            cornerRadius = cr,
                            style = restingStroke
                        )
                        if (glow > 0.01f) {
                            drawRoundRect(
                                brush = activeRimBrush,
                                alpha = glow.coerceIn(0f, 1f),
                                cornerRadius = cr,
                                style = activeStroke
                            )
                        }
                    }
                }
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = 14.dp,
                pulseColor = if (isAction) LiveRed else RootLightRed
            )
            .liquidGlassClickable(
                enabled = enabled,
                interactionSource = visualState.interactionSource,
                indication = ripple(color = if (isAction) LiveRed else RootLightRed),
                role = Role.Button,
                tapHapticType = HapticEventType.KEY_TAP,
                visualState = visualState,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        val baseSize = if (text.length > 2) 13.sp else 18.sp
        val fontSize = if (metrics.isCompactHeight) (baseSize.value - 2f).sp else baseSize
        Text(
            text = text,
            style = OscTextStyles.NumericInput.copy(fontSize = fontSize),
            color = textColor,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                scaleX = visualState.iconScale
                scaleY = visualState.iconScale
            }
        )
    }
}

@Composable
private fun LiquidIconKey(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isAction: Boolean = false,
    onClick: () -> Unit
) {
    val visualState = rememberVisualHapticState(
        pressedScale = 0.90f,
        pressedIconScale = 0.84f,
        jumpHeightDp = 2.6f,
        jumpExpandScale = 1.032f
    )
    val backspaceNudge = remember { Animatable(0f) }
    val isPressed = visualState.isPressedState
    LaunchedEffect(isPressed, visualState.reducedMotion) {
        if (visualState.reducedMotion) {
            backspaceNudge.snapTo(0f)
        } else {
            backspaceNudge.animateTo(
                targetValue = if (isPressed) -3.0f else 0f,
                animationSpec = spring(dampingRatio = 0.54f, stiffness = Spring.StiffnessHigh)
            )
        }
    }
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .liquidGlassJumpTransform(visualState)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = if (isAction) {
                        listOf(Color(0xE628050E), Color(0xEE130206), Color(0xF5070103))
                    } else {
                        listOf(Color(0xD91A1A22), Color(0xE60D0D12))
                    }
                )
            )
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) {
                    return@drawWithCache onDrawBehind {}
                }
                val r = 14.dp.toPx()
                val cr = CornerRadius(r, r)
                val inset = min(10.dp.toPx(), w * 0.25f)
                val glintY = 1.dp.toPx()
                val glintEnd = max(w - inset, inset + 1f)
                val glintStroke = 1.dp.toPx()
                val lineGlintBrush = Brush.horizontalGradient(
                    listOf(Color.Transparent, HighlightWhite.copy(alpha = 0.72f), Color.Transparent)
                )
                val touchSpotCenter = Offset(w * 0.5f, h * 0.45f)
                val touchSpotRadius = (w * 0.68f).coerceAtLeast(1f)
                val pressGlazeBrush = Brush.radialGradient(
                    colors = listOf(
                        RootLightRed.copy(alpha = 0.34f),
                        LiveRed.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = touchSpotCenter,
                    radius = touchSpotRadius
                )
                val restingRimBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.44f),
                        ChromaticCyanEdge.copy(alpha = 0.18f),
                        LiveRed.copy(alpha = 0.75f)
                    )
                )
                val activeRimBrush = Brush.verticalGradient(
                    colors = listOf(
                        RootLightRed.copy(alpha = 0.88f),
                        ChromaticCyanEdge.copy(alpha = 0.28f),
                        LiveRed
                    )
                )
                val restingStroke = Stroke(width = 0.9.dp.toPx())
                val activeStroke = Stroke(width = 1.25.dp.toPx())

                onDrawBehind {
                    val glow = visualState.highlightFactor
                    if (glow > 0.01f) {
                        drawCircle(
                            brush = pressGlazeBrush,
                            alpha = glow.coerceIn(0f, 1f),
                            radius = touchSpotRadius,
                            center = touchSpotCenter
                        )
                    }
                    if (w - inset > inset + 1f) {
                        drawLine(
                            brush = lineGlintBrush,
                            alpha = (0.70f + 0.26f * glow).coerceIn(0f, 1f),
                            start = Offset(inset, glintY),
                            end = Offset(glintEnd, glintY),
                            strokeWidth = glintStroke
                        )
                    }
                    drawRoundRect(
                        brush = restingRimBrush,
                        alpha = 1f - glow * 0.55f,
                        cornerRadius = cr,
                        style = restingStroke
                    )
                    if (glow > 0.01f) {
                        drawRoundRect(
                            brush = activeRimBrush,
                            alpha = glow.coerceIn(0f, 1f),
                            cornerRadius = cr,
                            style = activeStroke
                        )
                    }
                }
            }
            .liquidGlassPulseOverlay(
                visualState = visualState,
                cornerRadius = 14.dp,
                pulseColor = RootLightRed
            )
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = RootLightRed),
                role = Role.Button,
                tapHapticType = HapticEventType.KEY_TAP,
                visualState = visualState,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = LiveRed,
            modifier = Modifier
                .size(19.dp)
                .graphicsLayer {
                    scaleX = visualState.iconScale
                    scaleY = visualState.iconScale
                    translationX = backspaceNudge.value.dp.toPx()
                }
        )
    }
}

@Composable
private fun LiquidKeySmall(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val visualState = rememberVisualHapticState(
        pressedScale = 0.90f,
        pressedIconScale = 0.85f,
        jumpHeightDp = 2.6f,
        jumpExpandScale = 1.034f
    )
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .liquidGlassJumpTransform(visualState)
            .clip(shape)
            .liquidGlassClickable(
                interactionSource = visualState.interactionSource,
                indication = ripple(color = RootLightRed),
                role = Role.Button,
                tapHapticType = HapticEventType.KEY_TAP,
                visualState = visualState,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xD91A1A22), Color(0xEE09090D))))
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val r = 12.dp.toPx()
                    val cr = CornerRadius(r, r)
                    val pressGlazeBrush = Brush.radialGradient(
                        colors = listOf(
                            RootLightRed.copy(alpha = 0.34f),
                            LiveRed.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.5f, h * 0.45f),
                        radius = (w * 0.72f).coerceAtLeast(1f)
                    )
                    val restingRimBrush = Brush.verticalGradient(
                        listOf(
                            HighlightWhite.copy(alpha = 0.40f),
                            ChromaticCyanEdge.copy(alpha = 0.22f),
                            Crimson.copy(alpha = 0.45f)
                        )
                    )
                    val activeRimBrush = Brush.verticalGradient(
                        listOf(
                            RootLightRed.copy(alpha = 0.88f),
                            ChromaticCyanEdge.copy(alpha = 0.30f),
                            LiveRed.copy(alpha = 0.82f)
                        )
                    )
                    val restingStroke = Stroke(width = 0.9.dp.toPx())
                    val activeStroke = Stroke(width = 1.2.dp.toPx())
                    onDrawBehind {
                        val glow = visualState.highlightFactor
                        if (glow > 0.01f) {
                            drawRoundRect(
                                brush = pressGlazeBrush,
                                alpha = glow.coerceIn(0f, 1f),
                                cornerRadius = cr
                            )
                        }
                        drawRoundRect(
                            brush = restingRimBrush,
                            alpha = 1f - glow * 0.55f,
                            cornerRadius = cr,
                            style = restingStroke
                        )
                        if (glow > 0.01f) {
                            drawRoundRect(
                                brush = activeRimBrush,
                                alpha = glow.coerceIn(0f, 1f),
                                cornerRadius = cr,
                                style = activeStroke
                            )
                        }
                    }
                }
                .liquidGlassPulseOverlay(
                    visualState = visualState,
                    cornerRadius = 12.dp,
                    pulseColor = RootLightRed
                ),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalVisualHapticState provides visualState) {
                content()
            }
        }
    }
}
