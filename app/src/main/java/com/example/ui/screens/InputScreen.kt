package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onRetryLoadHistory: () -> Unit = {},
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
                    zIndexInOverlay = 1f,
                    useCropScaleToBounds = true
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
                    zIndexInOverlay = 1.2f,
                    useCropScaleToBounds = true
                )
            )

            val displayedErrors = remember(state.validationResult.errors, state.errorMessage) {
                if (state.errorMessage != null && state.errorMessage !in state.validationResult.errors) {
                    state.validationResult.errors + state.errorMessage
                } else {
                    state.validationResult.errors
                }
            }
            AnimatedVisibility(
                visible = displayedErrors.isNotEmpty(),
                enter = OscMotion.sectionExpandEnter(reducedMotion),
                exit = OscMotion.sectionExpandExit(reducedMotion)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ValidationErrorPanel(errors = displayedErrors)
                }
            }

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            RecentHistoryStripCard(
                history = state.history,
                historyState = state.historyState,
                onOpenHistory = onOpenHistory,
                onRetryLoad = onRetryLoadHistory,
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
                    orbDiameter = if (metrics.isCompactWidth) 44.dp else 50.dp,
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

        // Unified Concentric Segmented Mode Switcher
        LiquidGlassSegmentedControl(
            items = CannonOriginVariant.entries,
            selectedItem = selectedVariant,
            labelProvider = { it.displayName.uppercase() },
            testTagProvider = { "variant_${it.id}" },
            onSelect = onSelectVariant,
            compact = false,
            modifier = Modifier.oscSharedBounds(
                key = OscSharedKeys.MODE_CAPSULE,
                sharedScope = sharedScope,
                visibilityScope = screenVisibilityScope,
                clipShape = RoundedCornerShape(19.dp),
                zIndexInOverlay = 1.6f
            )
        )
    }
}

@Composable
private fun RecentHistoryStripCard(
    history: List<FiringHistoryEntry>,
    historyState: com.example.ui.HistoryListState,
    onOpenHistory: () -> Unit,
    onRetryLoad: () -> Unit,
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

            LiquidCompactActionButton(
                label = "VIEW ALL",
                isSelected = history.isNotEmpty(),
                modifier = Modifier.testTag("view_all_history_pill"),
                onClick = onOpenHistory
            )
        }

        AnimatedContent(
            targetState = historyState,
            contentKey = { st ->
                when (st) {
                    is com.example.ui.HistoryListState.Loading -> "loading"
                    is com.example.ui.HistoryListState.Empty -> "empty"
                    is com.example.ui.HistoryListState.Error -> "error:${st.message}"
                    is com.example.ui.HistoryListState.Ready -> "ready:${st.entries.take(2).map { it.id }}"
                }
            },
            transitionSpec = { OscMotion.panelCrossfadeWithSize(reducedMotion) },
            label = "RecentHistoryContent"
        ) { currentHistoryState ->
            when (currentHistoryState) {
                is com.example.ui.HistoryListState.Loading -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Loading recent firing solutions...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                }
                is com.example.ui.HistoryListState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentHistoryState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LiveRed,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        LiquidCompactActionButton(
                            label = "RETRY",
                            isSelected = true,
                            modifier = Modifier.testTag("recent_history_retry_pill"),
                            onClick = onRetryLoad
                        )
                    }
                }
                is com.example.ui.HistoryListState.Empty -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap the top-right play button to calculate and save solutions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                }
                is com.example.ui.HistoryListState.Ready -> {
                    val recentEntries = currentHistoryState.entries.take(2)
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
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .liquidGlassJumpTransform(itemVisualState)
                                        .testTag("quick_history_item_$idx")
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xCC040406))
                                        .drawWithCache {
                                            val r = 16.dp.toPx()
                                            val corner = CornerRadius(r, r)
                                            val restingStroke = Stroke(width = 0.8.dp.toPx())
                                            val activeStroke = Stroke(width = 1.15.dp.toPx())
                                            val restingRimBrush = Brush.horizontalGradient(
                                                listOf(
                                                    Color(0x28FFFFFF),
                                                    ChromaticCyanEdge.copy(alpha = 0.16f),
                                                    LiveRed.copy(alpha = 0.18f)
                                                )
                                            )
                                            val activeRimBrush = Brush.horizontalGradient(
                                                listOf(
                                                    RootLightRed.copy(alpha = 0.55f),
                                                    ChromaticCyanEdge.copy(alpha = 0.30f),
                                                    RootLightRed.copy(alpha = 0.85f)
                                                )
                                            )
                                            onDrawBehind {
                                                val glow = itemVisualState.highlightFactor
                                                if (glow > 0.01f) {
                                                    drawRoundRect(
                                                        color = RootPressedTint,
                                                        alpha = (glow * 0.65f).coerceIn(0f, 1f),
                                                        cornerRadius = corner
                                                    )
                                                }
                                                drawRoundRect(
                                                    brush = restingRimBrush,
                                                    alpha = 1f - glow * 0.6f,
                                                    cornerRadius = corner,
                                                    style = restingStroke
                                                )
                                                if (glow > 0.01f) {
                                                    drawRoundRect(
                                                        brush = activeRimBrush,
                                                        alpha = glow.coerceIn(0f, 1f),
                                                        cornerRadius = corner,
                                                        style = activeStroke
                                                    )
                                                }
                                            }
                                        }
                                        .liquidGlassPulseOverlay(
                                            visualState = itemVisualState,
                                            cornerRadius = 16.dp,
                                            pulseColor = RootLightRed
                                        )
                                        .liquidGlassClickable(
                                            interactionSource = itemVisualState.interactionSource,
                                            indication = ripple(color = RootLightRed),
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
                                                val nudge = if (itemVisualState.reducedMotion) {
                                                    0f
                                                } else {
                                                    (-2.5f * itemVisualState.highlightFactor.coerceIn(0f, 1f)).dp.toPx()
                                                }
                                                translationX = nudge
                                                translationY = nudge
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

            val isDefaultPreset = state.origin.x == 0.0 && state.origin.y == 64.0 && state.origin.z == 0.0
            val isSpawnPreset = state.origin.x == 0.0 && state.origin.y == 100.0 && state.origin.z == 0.0
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidCompactActionButton(
                    label = "0, 64, 0",
                    isSelected = isDefaultPreset,
                    modifier = Modifier.testTag("preset_origin_default"),
                    onClick = { onSetPreset(Coordinates(0.0, 64.0, 0.0)) }
                )
                LiquidCompactActionButton(
                    label = "SPAWN",
                    isSelected = isSpawnPreset,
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

                        LiquidCompactActionButton(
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
                                val isDrawerActive = isCurrentVariant && renderState.isPasscodeDrawerOpen
                                val keyTiltState = animateFloatAsState(
                                    targetValue = if (!reducedMotion && isDrawerActive) -18f else 0f,
                                    animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium),
                                    label = "PasscodePillKeyTilt"
                                )
                                Icon(
                                    imageVector = Icons.Default.VpnKey,
                                    contentDescription = null,
                                    tint = if (isDrawerActive) HighlightWhite else LiveRed,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .graphicsLayer {
                                            val pressTilt = if (vh?.reducedMotion == true) {
                                                0f
                                            } else {
                                                -14f * (vh?.highlightFactor ?: 0f)
                                            }
                                            rotationZ = keyTiltState.value + pressTilt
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
                LiquidGlassSegmentedControl(
                    items = FireMode.entries,
                    selectedItem = state.fireMode,
                    labelProvider = { it.name },
                    testTagProvider = { "fire_mode_${it.id}" },
                    onSelect = onSetFireMode,
                    compact = true,
                    modifier = Modifier.width(if (metrics.isCompactWidth) 132.dp else 148.dp)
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
                        if (metrics.isCompactWidth) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SFC_PAYLOAD_SIZES.forEach { size ->
                                    LiquidCircularSelectionButton(
                                        label = size.toString(),
                                        isSelected = renderState.nukeSize == size,
                                        diameter = 38.dp,
                                        onClick = { onSetNukeSize(size) },
                                        modifier = Modifier.testTag("sfc_size_$size")
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SFC_PAYLOAD_SIZES.forEach { size ->
                                    LiquidCircularSelectionButton(
                                        label = size.toString(),
                                        isSelected = renderState.nukeSize == size,
                                        diameter = 44.dp,
                                        onClick = { onSetNukeSize(size) },
                                        modifier = Modifier.testTag("sfc_size_$size")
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
        shape = RoundedCornerShape(20.dp),
        cornerRadius = 20.dp,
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
