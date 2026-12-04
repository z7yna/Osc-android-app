package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.domain.CannonOriginVariant
import com.example.domain.Coordinates
import com.example.domain.FireMode
import com.example.domain.FiringHistoryEntry
import com.example.domain.SFC_PAYLOAD_SIZES
import com.example.ui.FireControlUiState
import com.example.ui.components.*
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.haptics.liquidGlassJumpTransform
import com.example.ui.haptics.liquidGlassPulseOverlay
import com.example.ui.haptics.rememberVisualHapticState
import com.example.ui.theme.*
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun InputScreen(
    state: FireControlUiState,
    onSelectField: (ActiveField) -> Unit,
    onSetCannonVariant: (CannonOriginVariant) -> Unit,
    onSetFireMode: (FireMode) -> Unit,
    onSetOriginPreset: (Coordinates) -> Unit,
    onOpenPasscodeDrawer: () -> Unit,
    onDismissPasscodeDrawer: () -> Unit,
    onSetPasscode: (Int) -> Unit,
    onSetNukeSize: (Int) -> Unit,
    onCalculate: () -> Unit,
    onOpenHistory: () -> Unit,
    onApplyHistoryEntry: (FiringHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    renderPasscodeSheet: Boolean = true,
    sharedScope: SharedTransitionScope? = null,
    screenVisibilityScope: AnimatedVisibilityScope? = null,
    onPasscodeAnchorChanged: (Rect) -> Unit = {},
    onFieldAnchorChanged: (Rect) -> Unit = {},
    onScrollProgressChanged: (Float) -> Unit = {}
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Plain non-state map caches last state per variant so exiting mode interiors keep their own values
    val variantSnapshots = remember { HashMap<CannonOriginVariant, FireControlUiState>() }
    variantSnapshots[state.cannonVariant] = state

    val scrollProgress by remember {
        derivedStateOf {
            if (scrollState.maxValue > 0) {
                (scrollState.value.toFloat() / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
    }
    LaunchedEffect(scrollProgress) {
        onScrollProgressChanged(scrollProgress)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = metrics.horizontalPadding)
                .padding(top = 8.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppHeader(
                selectedVariant = state.cannonVariant,
                canCalculate = state.validationResult.isValid,
                historyCount = state.history.size,
                onSelectVariant = onSetCannonVariant,
                onCalculate = onCalculate,
                onOpenHistory = onOpenHistory,
                sharedScope = sharedScope,
                screenVisibilityScope = screenVisibilityScope
            )

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            CannonOriginCard(
                state = state,
                variantSnapshots = variantSnapshots,
                onSelectField = { field, anchor ->
                    anchor?.let(onFieldAnchorChanged)
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onSelectField(field)
                },
                onSetPreset = onSetOriginPreset,
                onOpenPasscodePicker = {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onOpenPasscodeDrawer()
                },
                onPasscodeAnchorChanged = onPasscodeAnchorChanged,
                cardModifier = Modifier.oscSharedBounds(
                    key = OscSharedKeys.SECONDARY_CARD,
                    sharedScope = sharedScope,
                    visibilityScope = screenVisibilityScope,
                    clipShape = RoundedCornerShape(22.dp),
                    zIndexInOverlay = 1f
                )
            )

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            TargetCard(
                state = state,
                variantSnapshots = variantSnapshots,
                onSelectField = { field, anchor ->
                    anchor?.let(onFieldAnchorChanged)
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onSelectField(field)
                },
                onSetFireMode = onSetFireMode,
                onSetNukeSize = onSetNukeSize,
                cardModifier = Modifier.oscSharedBounds(
                    key = OscSharedKeys.HERO_CARD,
                    sharedScope = sharedScope,
                    visibilityScope = screenVisibilityScope,
                    clipShape = RoundedCornerShape(22.dp),
                    zIndexInOverlay = 1.2f
                )
            )

            AnimatedVisibility(
                visible = !state.validationResult.isValid,
                enter = OscMotion.sectionExpandEnter(reducedMotion),
                exit = OscMotion.sectionExpandExit(reducedMotion)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ValidationErrorPanel(errors = state.validationResult.errors)
                }
            }

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            RecentHistoryStripCard(
                history = state.history,
                onOpenHistory = onOpenHistory,
                onApplyHistoryEntry = onApplyHistoryEntry
            )
        }

        if (renderPasscodeSheet) {
            PasscodePickerBottomSheet(
                isVisible = state.isPasscodeDrawerOpen,
                currentPasscode = state.passcode,
                onSelectPasscode = onSetPasscode,
                onDismiss = onDismissPasscodeDrawer
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AppHeader(
    selectedVariant: CannonOriginVariant,
    canCalculate: Boolean,
    historyCount: Int,
    onSelectVariant: (CannonOriginVariant) -> Unit,
    onCalculate: () -> Unit,
    onOpenHistory: () -> Unit,
    sharedScope: SharedTransitionScope? = null,
    screenVisibilityScope: AnimatedVisibilityScope? = null
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val emblemSize = if (metrics.isCompactWidth) 32.dp else 38.dp
                val emblemRotationState = animateFloatAsState(
                    targetValue = when (selectedVariant) {
                        CannonOriginVariant.OSC_MK6 -> 0f
                        CannonOriginVariant.OSC_MS -> 45f
                        CannonOriginVariant.OSC_SFC -> 90f
                    },
                    animationSpec = if (reducedMotion) {
                        tween(90)
                    } else {
                        spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
                    },
                    label = "EmblemVariantRotation"
                )
                Box(
                    modifier = Modifier
                        .size(emblemSize)
                        .oscSharedBounds(
                            key = OscSharedKeys.BRAND_ORB,
                            sharedScope = sharedScope,
                            visibilityScope = screenVisibilityScope,
                            clipShape = CircleShape,
                            zIndexInOverlay = 2.2f,
                            useScaleToBounds = true
                        )
                        .shadow(14.dp, CircleShape, spotColor = LiveRed.copy(alpha = 0.65f))
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xE63D0612),
                                    Color(0xE6140307),
                                    Color(0xF5050507)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(HighlightWhite.copy(alpha = 0.72f), LiveRed, DeepRed)
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GpsFixed,
                        contentDescription = "OSC Fire Control Emblem",
                        tint = HighlightWhite,
                        modifier = Modifier
                            .size(if (metrics.isCompactWidth) 16.dp else 19.dp)
                            .graphicsLayer {
                                rotationZ = emblemRotationState.value
                            }
                    )
                }

                Spacer(modifier = Modifier.width(if (metrics.isCompactWidth) 7.dp else 10.dp))

                Box(modifier = Modifier.weight(1f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .oscSharedBounds(
                                key = OscSharedKeys.HEADER_TITLE,
                                sharedScope = sharedScope,
                                visibilityScope = screenVisibilityScope,
                                zIndexInOverlay = 2f
                            )
                    ) {
                        Text(
                            text = "OSC FIRE CONTROL",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = if (metrics.isVeryNarrowWidth) 13.sp else if (metrics.isCompactWidth) 15.sp else MaterialTheme.typography.titleLarge.fontSize
                            ),
                            color = HighlightWhite,
                            letterSpacing = if (metrics.isCompactWidth) 0.6.sp else 1.2.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AnimatedContent(
                            targetState = selectedVariant,
                            transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                            label = "HeaderSubtitleVariant"
                        ) { variant ->
                            Text(
                                text = "ORBITAL STRIKE · ${variant.displayName.uppercase()}",
                                style = OscTextStyles.MicroLabel,
                                fontSize = if (metrics.isVeryNarrowWidth) 8.sp else 9.sp,
                                color = LiveRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (metrics.isCompactWidth) 2.dp else 4.dp)
            ) {
                HeaderHistoryButton(
                    count = historyCount,
                    onClick = onOpenHistory,
                    modifier = Modifier.oscSharedBounds(
                        key = OscSharedKeys.HISTORY_ORB,
                        sharedScope = sharedScope,
                        visibilityScope = screenVisibilityScope,
                        clipShape = CircleShape,
                        zIndexInOverlay = 2.1f,
                        useScaleToBounds = false
                    )
                )

                LiquidCircularPlayButton(
                    onClick = onCalculate,
                    enabled = canCalculate,
                    orbDiameter = if (metrics.isCompactWidth) 46.dp else 54.dp,
                    caption = null,
                    modifier = Modifier.oscSharedBounds(
                        key = OscSharedKeys.PRIMARY_ORB,
                        sharedScope = sharedScope,
                        visibilityScope = screenVisibilityScope,
                        clipShape = CircleShape,
                        zIndexInOverlay = 2.1f
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 8.dp else 14.dp))

        // Segmented Liquid Glass Mode Switcher with physically sliding crimson indicator pill
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .oscSharedBounds(
                    key = OscSharedKeys.MODE_CAPSULE,
                    sharedScope = sharedScope,
                    visibilityScope = screenVisibilityScope,
                    clipShape = RoundedCornerShape(999.dp),
                    zIndexInOverlay = 1.6f
                ),
            shape = RoundedCornerShape(999.dp),
            cornerRadius = 999.dp,
            accentRimColor = Crimson,
            contentPadding = PaddingValues(4.dp)
        ) {
            val variants = CannonOriginVariant.entries
            val selectedIndex = variants.indexOf(selectedVariant).coerceAtLeast(0)
            val gap = 4.dp
            var capsuleWidthPx by remember { mutableIntStateOf(0) }
            val density = LocalDensity.current

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { capsuleWidthPx = it.width }
            ) {
                val maxWidthDp = with(density) { capsuleWidthPx.toDp() }
                val tabWidth = ((maxWidthDp - gap * (variants.size - 1)) / variants.size).coerceAtLeast(0.dp)
                val targetIndicatorX = (tabWidth + gap) * selectedIndex
                val indicatorX by animateDpAsState(
                    targetValue = targetIndicatorX,
                    animationSpec = if (reducedMotion) {
                        tween(80)
                    } else {
                        spring(dampingRatio = 0.78f, stiffness = 400f)
                    },
                    label = "ModeIndicatorSlideX"
                )

                // Single physical sliding Liquid Glass pill glinting across tabs
                if (tabWidth > 0.dp) {
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorX)
                            .width(tabWidth)
                            .height(40.dp)
                            .shadow(
                                elevation = 12.dp,
                                shape = RoundedCornerShape(999.dp),
                                spotColor = LiveRed.copy(alpha = 0.72f)
                            )
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xE6520718), Color(0xEB27020A))
                                )
                            )
                            .drawBehind {
                                val w = size.width
                                if (w <= 1f || size.height <= 1f) return@drawBehind
                                val inset = min(12.dp.toPx(), w * 0.25f)
                                if (w - inset > inset + 1f) {
                                    drawLine(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                HighlightWhite.copy(alpha = 0.72f),
                                                Color.Transparent
                                            )
                                        ),
                                        start = Offset(inset, 1.dp.toPx()),
                                        end = Offset(max(w - inset, inset + 1f), 1.dp.toPx()),
                                        strokeWidth = 1.25.dp.toPx()
                                    )
                                }
                            }
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(HighlightWhite.copy(alpha = 0.62f), LiveRed)
                                ),
                                shape = RoundedCornerShape(999.dp)
                            )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    variants.forEach { variant ->
                        val isSelected = selectedVariant == variant
                        val visualState = rememberVisualHapticState(
                            pressedScale = 0.945f,
                            pressedIconScale = 0.92f,
                            jumpHeightDp = 2.6f,
                            jumpExpandScale = 1.032f
                        )
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected || visualState.isPressedState) HighlightWhite else SecondaryText,
                            animationSpec = if (reducedMotion) tween(80) else OscMotion.colorTween(190),
                            label = "VariantTextColor"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .minimumInteractiveComponentSize()
                                .liquidGlassJumpTransform(visualState)
                                .testTag("variant_${variant.id}")
                                .clip(RoundedCornerShape(999.dp))
                                .drawBehind {
                                    val w = size.width
                                    val h = size.height
                                    if (w <= 1f || h <= 1f) return@drawBehind
                                    val pressGlow = visualState.highlightFactor
                                    if (pressGlow > 0.01f) {
                                        val radius = h / 2f
                                        drawRoundRect(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    HighlightWhite.copy(alpha = (0.18f * pressGlow).coerceIn(0f, 1f)),
                                                    LiveRed.copy(alpha = (0.16f * pressGlow).coerceIn(0f, 1f)),
                                                    Color.Transparent
                                                ),
                                                center = Offset(w * 0.5f, h * 0.35f),
                                                radius = (w * 0.65f).coerceAtLeast(1f)
                                            ),
                                            cornerRadius = CornerRadius(radius, radius)
                                        )
                                    }
                                }
                                .liquidGlassPulseOverlay(
                                    visualState = visualState,
                                    cornerRadius = 999.dp,
                                    pulseColor = LiveRed
                                )
                                .liquidGlassClickable(
                                    interactionSource = visualState.interactionSource,
                                    indication = ripple(color = LiveRed),
                                    role = Role.Tab,
                                    tapHapticType = HapticEventType.SELECTION,
                                    visualState = visualState,
                                    onClick = { onSelectVariant(variant) }
                                )
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = variant.displayName.uppercase(),
                                style = OscTextStyles.MicroLabel.copy(
                                    fontSize = if (metrics.isVeryNarrowWidth) 9.sp else OscTextStyles.MicroLabel.fontSize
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
    }
}

@Composable
private fun RecentHistoryStripCard(
    history: List<FiringHistoryEntry>,
    onOpenHistory: () -> Unit,
    onApplyHistoryEntry: (FiringHistoryEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .oscAnimateContentSize(reducedMotion),
        isHighlighted = false
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = LiveRed,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "RECENT SOLUTIONS (${history.size}/5)",
                    style = OscTextStyles.SectionTitle,
                    color = HighlightWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            LiquidGlassPill(
                label = "VIEW ALL",
                isSelected = history.isNotEmpty(),
                modifier = Modifier.testTag("view_all_history_pill"),
                onClick = onOpenHistory
            )
        }

        AnimatedContent(
            targetState = history.take(2),
            contentKey = { entries -> entries.map { it.id } },
            transitionSpec = { OscMotion.panelCrossfadeWithSize(reducedMotion) },
            label = "RecentHistoryContent"
        ) { recentEntries ->
            if (recentEntries.isEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the top-right play button to calculate and save solutions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentEntries.forEachIndexed { idx, entry ->
                            key(entry.id) {
                                val itemVisualState = rememberVisualHapticState(
                                    pressedScale = 0.97f,
                                    pressedIconScale = 0.86f,
                                    jumpHeightDp = 2.8f,
                                    jumpExpandScale = 1.022f
                                )
                                val arrowNudgeState = animateFloatAsState(
                                    targetValue = if (itemVisualState.isPressedState && !itemVisualState.reducedMotion) -2.5f else 0f,
                                    animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessHigh),
                                    label = "QuickHistoryArrowNudge"
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .liquidGlassJumpTransform(itemVisualState)
                                        .testTag("quick_history_item_$idx")
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xCC040406))
                                        .drawBehind {
                                            val glow = itemVisualState.highlightFactor
                                            val r = 12.dp.toPx()
                                            drawRoundRect(
                                                brush = Brush.horizontalGradient(
                                                    listOf(
                                                        Color(0x28FFFFFF),
                                                        ChromaticCyanEdge.copy(alpha = (0.16f + 0.18f * glow).coerceIn(0f, 1f)),
                                                        LiveRed.copy(alpha = (0.18f + 0.50f * glow).coerceIn(0f, 1f))
                                                    )
                                                ),
                                                cornerRadius = CornerRadius(r, r),
                                                style = Stroke(width = (0.8f + 0.35f * glow).dp.toPx())
                                            )
                                        }
                                        .liquidGlassPulseOverlay(
                                            visualState = itemVisualState,
                                            cornerRadius = 12.dp,
                                            pulseColor = LiveRed
                                        )
                                        .liquidGlassClickable(
                                            interactionSource = itemVisualState.interactionSource,
                                            indication = ripple(color = LiveRed),
                                            role = Role.Button,
                                            tapHapticType = HapticEventType.SELECTION,
                                            visualState = itemVisualState,
                                            onClick = {
                                                onApplyHistoryEntry(entry)
                                                Toast.makeText(
                                                    context,
                                                    "Loaded target (${entry.targetX.toInt()}, ${entry.targetY.toInt()}, ${entry.targetZ.toInt()})",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        )
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "TGT ${entry.targetX.toInt()}, ${entry.targetY.toInt()}, ${entry.targetZ.toInt()}",
                                            style = OscTextStyles.NumericCompact,
                                            color = HighlightWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${entry.cannonVariant.displayName} · ${"%,d".format(entry.totalTnt)} TNT · ${"%,.0f".format(entry.distance)}m",
                                            style = OscTextStyles.MicroLabel,
                                            fontSize = 9.sp,
                                            color = SecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.NorthWest,
                                        contentDescription = "Restore inputs",
                                        tint = LiveRed,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .graphicsLayer {
                                                scaleX = itemVisualState.iconScale
                                                scaleY = itemVisualState.iconScale
                                                translationX = arrowNudgeState.value.dp.toPx()
                                                translationY = arrowNudgeState.value.dp.toPx()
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CannonOriginCard(
    state: FireControlUiState,
    variantSnapshots: Map<CannonOriginVariant, FireControlUiState>,
    onSelectField: (ActiveField, Rect?) -> Unit,
    onSetPreset: (Coordinates) -> Unit,
    onOpenPasscodePicker: () -> Unit,
    onPasscodeAnchorChanged: (Rect) -> Unit,
    cardModifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val wellGap = if (metrics.isCompactWidth) 5.dp else 8.dp

    GlassCard(
        modifier = cardModifier.fillMaxWidth(),
        isHighlighted = false
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "CANNON ORIGIN",
                style = OscTextStyles.SectionTitle,
                color = HighlightWhite,
                modifier = Modifier.align(Alignment.CenterVertically)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidGlassPill(
                    label = "0, 64, 0",
                    modifier = Modifier.testTag("preset_origin_default"),
                    onClick = { onSetPreset(Coordinates(0.0, 64.0, 0.0)) }
                )
                LiquidGlassPill(
                    label = "SPAWN",
                    modifier = Modifier.testTag("preset_origin_spawn"),
                    onClick = { onSetPreset(Coordinates(0.0, 100.0, 0.0)) }
                )
            }
        }

        AnimatedContent(
            targetState = state.cannonVariant,
            contentKey = { it },
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                OscMotion.modeSwitchTransition(forward = forward, reducedMotion = reducedMotion)
            },
            label = "OriginCardModeBody"
        ) { renderedVariant ->
            val renderState = if (renderedVariant == state.cannonVariant) {
                state
            } else {
                variantSnapshots[renderedVariant] ?: state
            }
            val isCurrentVariant = renderedVariant == state.cannonVariant
            val isSfc = renderedVariant == CannonOriginVariant.OSC_SFC

            Column(modifier = Modifier.fillMaxWidth()) {
                // Origin X / Y / Z Wells
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(wellGap)
                ) {
                    AnchoredWell(
                        label = "ORIGIN X",
                        value = renderState.originXStr,
                        isActive = isCurrentVariant && renderState.activeField == ActiveField.ORIGIN_X,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("origin_x_well"),
                        onSelect = { rect -> onSelectField(ActiveField.ORIGIN_X, rect) }
                    )
                    AnchoredWell(
                        label = "ORIGIN Y",
                        value = renderState.originYStr,
                        isActive = isCurrentVariant && renderState.activeField == ActiveField.ORIGIN_Y,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("origin_y_well"),
                        onSelect = { rect -> onSelectField(ActiveField.ORIGIN_Y, rect) }
                    )
                    AnchoredWell(
                        label = "ORIGIN Z",
                        value = renderState.originZStr,
                        isActive = isCurrentVariant && renderState.activeField == ActiveField.ORIGIN_Z,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("origin_z_well"),
                        onSelect = { rect -> onSelectField(ActiveField.ORIGIN_Z, rect) }
                    )
                }

                if (!isSfc) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Requires chunk alignment (÷ 16)",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = if (metrics.isCompactWidth) 11.5.sp else MaterialTheme.typography.bodyMedium.fontSize
                            ),
                            color = SecondaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )

                        LiquidGlassPill(
                            label = "CODE ${renderState.passcodeStr}",
                            isSelected = isCurrentVariant && renderState.isPasscodeDrawerOpen,
                            modifier = Modifier
                                .testTag("passcode_well")
                                .onGloballyPositioned { coords ->
                                    if (isCurrentVariant) {
                                        onPasscodeAnchorChanged(coords.boundsInRoot())
                                    }
                                },
                            onClick = onOpenPasscodePicker,
                            leadingIcon = {
                                val vh = LocalVisualHapticState.current
                                val keyTiltState = animateFloatAsState(
                                    targetValue = when {
                                        vh?.reducedMotion == true -> 0f
                                        vh?.isPressedState == true -> -22f
                                        isCurrentVariant && renderState.isPasscodeDrawerOpen -> -18f
                                        else -> 0f
                                    },
                                    animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium),
                                    label = "PasscodePillKeyTilt"
                                )
                                Icon(
                                    imageVector = Icons.Default.VpnKey,
                                    contentDescription = null,
                                    tint = if ((isCurrentVariant && renderState.isPasscodeDrawerOpen) || vh?.isPressedState == true) {
                                        HighlightWhite
                                    } else {
                                        LiveRed
                                    },
                                    modifier = Modifier
                                        .size(13.dp)
                                        .graphicsLayer {
                                            rotationZ = keyTiltState.value
                                        }
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetCard(
    state: FireControlUiState,
    variantSnapshots: Map<CannonOriginVariant, FireControlUiState>,
    onSelectField: (ActiveField, Rect?) -> Unit,
    onSetFireMode: (FireMode) -> Unit,
    onSetNukeSize: (Int) -> Unit,
    cardModifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val isSfc = state.cannonVariant == CannonOriginVariant.OSC_SFC
    val isHighlighted = state.activeField in listOf(
        ActiveField.TARGET_X, ActiveField.TARGET_Y, ActiveField.TARGET_Z,
        ActiveField.NUKE_SIZE, ActiveField.STAB_DEPTH, ActiveField.MAGAZINE_SLOT
    )
    val wellGap = if (metrics.isCompactWidth) 5.dp else 8.dp

    GlassCard(
        modifier = cardModifier.fillMaxWidth(),
        isHighlighted = isHighlighted
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "TARGET COORDINATES",
                style = OscTextStyles.SectionTitle,
                color = HighlightWhite,
                modifier = Modifier.align(Alignment.CenterVertically)
            )

            // Fire Mode Toggle (Nuke vs Stab)
            AnimatedVisibility(
                visible = !isSfc,
                enter = if (reducedMotion) {
                    fadeIn(tween(90))
                } else {
                    expandHorizontally(
                        expandFrom = Alignment.End,
                        animationSpec = OscMotion.layoutSizeSpring()
                    ) + fadeIn(tween(200)) + scaleIn(
                        initialScale = 0.92f,
                        animationSpec = OscMotion.sheetScaleSpring()
                    )
                },
                exit = if (reducedMotion) {
                    fadeOut(tween(75))
                } else {
                    shrinkHorizontally(
                        shrinkTowards = Alignment.End,
                        animationSpec = OscMotion.layoutSizeSpring()
                    ) + fadeOut(tween(150)) + scaleOut(
                        targetScale = 0.92f,
                        animationSpec = OscMotion.sheetScaleSpring()
                    )
                }
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xCC040406))
                        .border(0.8.dp, Color(0x26FFFFFF), RoundedCornerShape(999.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    LiquidGlassPill(
                        label = "NUKE",
                        isSelected = state.fireMode == FireMode.NUKE,
                        modifier = Modifier.testTag("fire_mode_nuke"),
                        onClick = { onSetFireMode(FireMode.NUKE) }
                    )
                    LiquidGlassPill(
                        label = "STAB",
                        isSelected = state.fireMode == FireMode.STAB,
                        modifier = Modifier.testTag("fire_mode_stab"),
                        onClick = { onSetFireMode(FireMode.STAB) }
                    )
                }
            }
        }

        AnimatedContent(
            targetState = state.cannonVariant,
            contentKey = { it },
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                OscMotion.modeSwitchTransition(forward = forward, reducedMotion = reducedMotion)
            },
            label = "TargetCardModeBody"
        ) { renderedVariant ->
            val renderState = if (renderedVariant == state.cannonVariant) {
                state
            } else {
                variantSnapshots[renderedVariant] ?: state
            }
            val isCurrentVariant = renderedVariant == state.cannonVariant
            val renderedSfc = renderedVariant == CannonOriginVariant.OSC_SFC

            Column(modifier = Modifier.fillMaxWidth()) {
                // Target X / Y / Z Wells
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(wellGap)
                ) {
                    AnchoredWell(
                        label = "TARGET X",
                        value = renderState.targetXStr,
                        isActive = isCurrentVariant && renderState.activeField == ActiveField.TARGET_X,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("target_x_well"),
                        onSelect = { rect -> onSelectField(ActiveField.TARGET_X, rect) }
                    )
                    AnchoredWell(
                        label = "TARGET Y",
                        value = renderState.targetYStr,
                        isActive = isCurrentVariant && renderState.activeField == ActiveField.TARGET_Y,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("target_y_well"),
                        onSelect = { rect -> onSelectField(ActiveField.TARGET_Y, rect) }
                    )
                    AnchoredWell(
                        label = "TARGET Z",
                        value = renderState.targetZStr,
                        isActive = isCurrentVariant && renderState.activeField == ActiveField.TARGET_Z,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("target_z_well"),
                        onSelect = { rect -> onSelectField(ActiveField.TARGET_Z, rect) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (renderedSfc) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "PAYLOAD SIZE (BLOCKS)",
                            style = OscTextStyles.MicroLabel,
                            color = SecondaryText
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (metrics.isVeryNarrowWidth) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SFC_PAYLOAD_SIZES.forEach { size ->
                                    val isSelected = renderState.nukeSize == size
                                    LiquidGlassPill(
                                        label = size.toString(),
                                        isSelected = isSelected,
                                        modifier = Modifier.testTag("sfc_size_$size"),
                                        onClick = { onSetNukeSize(size) }
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SFC_PAYLOAD_SIZES.forEach { size ->
                                    val isSelected = renderState.nukeSize == size
                                    LiquidGlassPill(
                                        label = size.toString(),
                                        isSelected = isSelected,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("sfc_size_$size"),
                                        onClick = { onSetNukeSize(size) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val showMagazine = renderedVariant == CannonOriginVariant.OSC_MK6
                    val isNuke = renderState.fireMode == FireMode.NUKE
                    val label = if (isNuke) "NUKE SIZE" else "STAB DEPTH"
                    val nukeTntCount = (renderState.nukeSize * (renderState.nukeSize + 1)) / 2
                    val sublabel = if (isNuke) "$nukeTntCount TNT" else "BLOCKS"
                    val value = if (isNuke) renderState.nukeSizeStr else renderState.stabDepthStr
                    val field = if (isNuke) ActiveField.NUKE_SIZE else ActiveField.STAB_DEPTH

                    if (showMagazine) {
                        Layout(
                            modifier = Modifier.fillMaxWidth(),
                            content = {
                                AnchoredWell(
                                    label = label,
                                    sublabel = sublabel,
                                    value = value,
                                    isActive = isCurrentVariant && renderState.activeField == field,
                                    modifier = Modifier.testTag("payload_well"),
                                    onSelect = { rect -> onSelectField(field, rect) }
                                )
                                AnchoredWell(
                                    label = "MAGAZINE",
                                    sublabel = "0 – 15",
                                    value = renderState.magazineSlotStr,
                                    isActive = isCurrentVariant && renderState.activeField == ActiveField.MAGAZINE_SLOT,
                                    modifier = Modifier.testTag("magazine_well"),
                                    onSelect = { rect -> onSelectField(ActiveField.MAGAZINE_SLOT, rect) }
                                )
                            }
                        ) { measurables, constraints ->
                            val totalW = constraints.maxWidth
                            val gapPx = wellGap.roundToPx()
                            val cellW = ((totalW - gapPx) / 2).coerceAtLeast(0)
                            val p0 = measurables[0].measure(constraints.copy(minWidth = cellW, maxWidth = cellW))
                            val p1 = measurables[1].measure(constraints.copy(minWidth = cellW, maxWidth = cellW))
                            val h = maxOf(p0.height, p1.height)
                            layout(totalW, h) {
                                p0.placeRelative(0, (h - p0.height) / 2)
                                p1.placeRelative(cellW + gapPx, (h - p1.height) / 2)
                            }
                        }
                    } else {
                        AnchoredWell(
                            label = label,
                            sublabel = sublabel,
                            value = value,
                            isActive = isCurrentVariant && renderState.activeField == field,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payload_well"),
                            onSelect = { rect -> onSelectField(field, rect) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnchoredWell(
    label: String,
    value: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    onSelect: (Rect?) -> Unit
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    LiquidGlassWell(
        label = label,
        value = value,
        isActive = isActive,
        sublabel = sublabel,
        modifier = modifier.onGloballyPositioned { coords ->
            bounds = coords.boundsInRoot()
        },
        onClick = { onSelect(bounds) }
    )
}

@Composable
private fun ValidationErrorPanel(errors: List<String>) {
    val reducedMotion = LocalReducedMotion.current
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .oscAnimateContentSize(reducedMotion),
        shape = RoundedCornerShape(18.dp),
        cornerRadius = 18.dp,
        isHighlighted = true,
        accentRimColor = LiveRed,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Validation Warning",
                    tint = LiveRed,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "VALIDATION WARNINGS",
                    style = OscTextStyles.MicroLabel,
                    color = LiveRed
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            errors.forEach { err ->
                Text(
                    text = "• $err",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HighlightWhite.copy(alpha = 0.88f),
                    modifier = Modifier.padding(vertical = 1.5.dp)
                )
            }
        }
    }
}
