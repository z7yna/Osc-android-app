package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CannonOriginVariant
import com.example.domain.FiringHistoryEntry
import com.example.ui.components.*
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.haptics.liquidGlassJumpTransform
import com.example.ui.haptics.liquidGlassPulseOverlay
import com.example.ui.haptics.rememberVisualHapticState
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HistoryScreen(
    history: List<FiringHistoryEntry>,
    onSelectEntry: (FiringHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    sharedScope: SharedTransitionScope? = null,
    screenVisibilityScope: AnimatedVisibilityScope? = null,
    onScrollProgressChanged: (Float) -> Unit = {}
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val context = LocalContext.current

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

    // Shared hero/secondary entries (#0/#1) remain solid from frame 0; entries #2+ cascade gently
    var revealedCount by remember(history.size, reducedMotion) {
        mutableIntStateOf(if (reducedMotion) history.size else 2)
    }
    LaunchedEffect(history.size, reducedMotion) {
        if (reducedMotion) {
            revealedCount = history.size
        } else {
            revealedCount = 2
            for (i in 3..history.size.coerceAtLeast(2)) {
                delay(35L)
                revealedCount = i
            }
        }
    }

    BackHandler {
        onBack()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("history_view"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = metrics.horizontalPadding)
                .padding(top = 12.dp, bottom = 44.dp)
        ) {
            // Top Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (metrics.isCompactWidth) 6.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassActionButton(
                        text = "INPUTS",
                        onClick = onBack,
                        isPrimaryRed = false,
                        modifier = Modifier
                            .oscSharedBounds(
                                key = OscSharedKeys.NAV_BACK_PILL,
                                sharedScope = sharedScope,
                                visibilityScope = screenVisibilityScope,
                                clipShape = RoundedCornerShape(16.dp),
                                zIndexInOverlay = 2f
                            )
                            .testTag("history_back_button"),
                        leadingIcon = {
                            val vh = LocalVisualHapticState.current
                            val arrowNudgeState = animateFloatAsState(
                                targetValue = if (vh?.isPressedState == true && !vh.reducedMotion) -3.0f else 0f,
                                animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessHigh),
                                label = "HistoryBackArrowNudge"
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Inputs",
                                tint = HighlightWhite,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer {
                                        translationX = arrowNudgeState.value.dp.toPx()
                                    }
                            )
                        }
                    )
                }

                Box(modifier = Modifier.weight(0.9f)) {
                    GlassActionButton(
                        text = "CLEAR",
                        onClick = onClearHistory,
                        enabled = history.isNotEmpty(),
                        isPrimaryRed = true,
                        modifier = Modifier
                            .oscSharedBounds(
                                key = OscSharedKeys.PRIMARY_ORB,
                                sharedScope = sharedScope,
                                visibilityScope = screenVisibilityScope,
                                clipShape = RoundedCornerShape(16.dp),
                                zIndexInOverlay = 2.1f
                            )
                            .testTag("history_clear_button"),
                        leadingIcon = {
                            val vh = LocalVisualHapticState.current
                            val sweepTiltState = animateFloatAsState(
                                targetValue = if (vh?.isPressedState == true && !vh.reducedMotion) -14f else 0f,
                                animationSpec = spring(dampingRatio = 0.54f, stiffness = Spring.StiffnessMedium),
                                label = "ClearSweepTilt"
                            )
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear History",
                                tint = if (history.isNotEmpty()) HighlightWhite else MutedText,
                                modifier = Modifier
                                    .size(17.dp)
                                    .graphicsLayer {
                                        rotationZ = sweepTiltState.value
                                    }
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            // Header Title, Brand Orb & Count Pill linked with SharedTransitionScope
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .oscSharedBounds(
                                key = OscSharedKeys.BRAND_ORB,
                                sharedScope = sharedScope,
                                visibilityScope = screenVisibilityScope,
                                clipShape = CircleShape,
                                zIndexInOverlay = 2.2f,
                                useScaleToBounds = true
                            )
                            .clip(CircleShape)
                            .background(Color(0xE628040C))
                            .border(0.9.dp, LiveRed, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = null,
                            tint = HighlightWhite,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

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
                            text = "FIRING HISTORY",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = if (metrics.isCompactWidth) 18.sp else MaterialTheme.typography.headlineMedium.fontSize
                            ),
                            color = HighlightWhite,
                            letterSpacing = 1.4.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "LAST 5 SOLUTIONS · TAP TO RE-POPULATE INPUTS",
                            style = OscTextStyles.MicroLabel,
                            fontSize = if (metrics.isCompactWidth) 9.sp else OscTextStyles.MicroLabel.fontSize,
                            color = LiveRed,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .oscSharedBounds(
                            key = OscSharedKeys.HISTORY_ORB,
                            sharedScope = sharedScope,
                            visibilityScope = screenVisibilityScope,
                            clipShape = RoundedCornerShape(999.dp),
                            zIndexInOverlay = 2.1f,
                            useScaleToBounds = false
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0x28FF1744))
                        .border(0.8.dp, LiveRed.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    AnimatedContent(
                        targetState = history.size,
                        transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                        label = "HistoryCounterTransition"
                    ) { count ->
                        Text(
                            text = "$count / 5",
                            style = OscTextStyles.NumericCompact,
                            fontSize = 11.sp,
                            color = HighlightWhite
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            // Single shared HERO_CARD slot guarantees unique key registration even during CLEAR crossfade
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .oscSharedBounds(
                        key = OscSharedKeys.HERO_CARD,
                        sharedScope = sharedScope,
                        visibilityScope = screenVisibilityScope,
                        clipShape = RoundedCornerShape(22.dp),
                        zIndexInOverlay = 1.2f,
                        useCropScaleToBounds = true
                    )
            ) {
                AnimatedContent(
                    targetState = history.firstOrNull(),
                    contentKey = { it?.id ?: -1L },
                    transitionSpec = { OscMotion.panelCrossfadeWithSize(reducedMotion) },
                    label = "HistoryHeroSlotTransition",
                    modifier = Modifier.fillMaxWidth()
                ) { topEntry ->
                    if (topEntry == null) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            isHighlighted = false
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xCC060608))
                                        .border(0.9.dp, Color(0x33FFFFFF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = "Empty History",
                                        tint = LiveRed,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "NO FIRING SOLUTIONS STORED",
                                    style = OscTextStyles.SectionTitle,
                                    color = HighlightWhite,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Calculate a firing solution to log up to 5 recent configurations here for instant recall.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SecondaryText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        HistoryEntryCard(
                            index = 0,
                            entry = topEntry,
                            modifier = Modifier
                                .padding(bottom = 12.dp)
                                .testTag("history_entry_0"),
                            onClick = {
                                onSelectEntry(topEntry)
                                Toast.makeText(
                                    context,
                                    "Loaded target (${topEntry.targetX.toInt()}, ${topEntry.targetY.toInt()}, ${topEntry.targetZ.toInt()})",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }

            // Retain tail entries across exit animation so clearing history collapses #2..#5 smoothly
            var retainedTailEntries by remember { mutableStateOf(history.drop(1)) }
            if (history.size > 1) {
                retainedTailEntries = history.drop(1)
            }
            AnimatedVisibility(
                visible = history.size > 1,
                enter = OscMotion.sectionExpandEnter(reducedMotion),
                exit = OscMotion.sectionExpandExit(reducedMotion)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    retainedTailEntries.forEachIndexed { offsetIdx, entry ->
                        key(entry.id) {
                            val index = offsetIdx + 1
                            val isShown = reducedMotion || revealedCount > index
                            val revealProgressState = animateFloatAsState(
                                targetValue = if (isShown) 1f else 0f,
                                animationSpec = if (reducedMotion) {
                                    tween(90)
                                } else {
                                    spring(dampingRatio = 0.84f, stiffness = 360f)
                                },
                                label = "HistoryCardReveal_$index"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .let { base ->
                                        if (index == 1) {
                                            base.oscSharedBounds(
                                                key = OscSharedKeys.SECONDARY_CARD,
                                                sharedScope = sharedScope,
                                                visibilityScope = screenVisibilityScope,
                                                clipShape = RoundedCornerShape(20.dp),
                                                zIndexInOverlay = 1f,
                                                useCropScaleToBounds = true
                                            )
                                        } else {
                                            base.graphicsLayer {
                                                val p = revealProgressState.value.coerceIn(0f, 1f)
                                                alpha = p
                                                if (!reducedMotion) {
                                                    translationY = (1f - p) * 14.dp.toPx()
                                                    val s = 0.975f + 0.025f * p
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                            }
                                        }
                                    }
                            ) {
                                HistoryEntryCard(
                                    index = index,
                                    entry = entry,
                                    modifier = Modifier
                                        .padding(bottom = 12.dp)
                                        .testTag("history_entry_$index"),
                                    onClick = {
                                        onSelectEntry(entry)
                                        Toast.makeText(
                                            context,
                                            "Loaded target (${entry.targetX.toInt()}, ${entry.targetY.toInt()}, ${entry.targetZ.toInt()})",
                                            Toast.LENGTH_SHORT
                                        ).show()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryEntryCard(
    index: Int,
    entry: FiringHistoryEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val metrics = LocalPopupMetrics.current
    val visualState = rememberVisualHapticState(
        pressedScale = 0.97f,
        pressedIconScale = 0.86f,
        jumpHeightDp = 3.0f,
        jumpExpandScale = 1.022f
    )
    val restoreNudge = remember { Animatable(0f) }
    val entryPressed = visualState.isPressedState
    LaunchedEffect(entryPressed, visualState.reducedMotion) {
        if (visualState.reducedMotion) {
            restoreNudge.snapTo(0f)
        } else {
            restoreNudge.animateTo(
                targetValue = if (entryPressed) -2.5f else 0f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessHigh)
            )
        }
    }

    val timeLabel = remember(entry.id) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.id))
    }

    val variantModeLabel = if (entry.cannonVariant == CannonOriginVariant.OSC_SFC) {
        "${entry.cannonVariant.displayName.uppercase()} · ${entry.nukeSize}B"
    } else {
        val modeShort = if (entry.fireMode.id == "nuke") "NUKE ${entry.nukeSize}" else "STAB ${entry.stabDepth}"
        "${entry.cannonVariant.displayName.uppercase()} · $modeShort"
    }

    CompositionLocalProvider(LocalVisualHapticState provides visualState) {
        LiquidGlassSurface(
            modifier = modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .liquidGlassJumpTransform(visualState)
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
            shape = RoundedCornerShape(20.dp),
            cornerRadius = 20.dp,
            isHighlighted = index == 0,
            accentRimColor = if (index == 0) LiveRed else Crimson,
            contentPadding = PaddingValues(metrics.cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top Row: Index + Variant/Mode + Timestamp + Restore Cue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (index == 0) Color(0x38FF1744) else Color(0xCC060608))
                                .border(
                                    0.8.dp,
                                    if (index == 0) LiveRed else Color(0x2EFFFFFF),
                                    RoundedCornerShape(999.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "#${index + 1}",
                                style = OscTextStyles.NumericCompact,
                                fontSize = 10.sp,
                                color = if (index == 0) LiveRed else HighlightWhite
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = variantModeLabel,
                            style = OscTextStyles.MicroLabel,
                            color = HighlightWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = timeLabel,
                            style = OscTextStyles.NumericCompact,
                            fontSize = 10.sp,
                            color = SecondaryText
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.NorthWest,
                            contentDescription = "Restore inputs",
                            tint = LiveRed,
                            modifier = Modifier
                                .size(14.dp)
                                .graphicsLayer {
                                    scaleX = visualState.iconScale
                                    scaleY = visualState.iconScale
                                    translationX = restoreNudge.value.dp.toPx()
                                    translationY = restoreNudge.value.dp.toPx()
                                }
                        )
                    }
                }

            Spacer(modifier = Modifier.height(10.dp))

            // Recessed Target & Origin Coordinates Row
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC040406))
                    .border(0.8.dp, Color(0x20FFFFFF), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        text = "TARGET",
                        style = OscTextStyles.MicroLabel,
                        fontSize = 9.sp,
                        color = LiveRed
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${entry.targetX.toInt()}, ${entry.targetY.toInt()}, ${entry.targetZ.toInt()}",
                        style = OscTextStyles.NumericCompact,
                        fontSize = if (metrics.isCompactWidth) 12.5.sp else 14.sp,
                        color = HighlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column {
                    Text(
                        text = "ORIGIN",
                        style = OscTextStyles.MicroLabel,
                        fontSize = 9.sp,
                        color = SecondaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${entry.originX.toInt()}, ${entry.originY.toInt()}, ${entry.originZ.toInt()}",
                        style = OscTextStyles.NumericCompact,
                        fontSize = if (metrics.isCompactWidth) 11.sp else 12.sp,
                        color = SecondaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Telemetry Footer Strip
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HistoryMetricChip("DST", "${"%,.0f".format(entry.distance)}m")
                HistoryMetricChip("AZM", "${"%.1f".format(entry.azimuthDegrees)}°")
                HistoryMetricChip("TNT", "%,d".format(entry.totalTnt), highlight = true)
                HistoryMetricChip("TIME", entry.timeEstimate)
            }
        }
        }
    }
}

@Composable
private fun HistoryMetricChip(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$label ",
            style = OscTextStyles.MicroLabel,
            fontSize = 9.sp,
            color = MutedText
        )
        Text(
            text = value,
            style = OscTextStyles.NumericCompact,
            fontSize = 11.sp,
            color = if (highlight) LiveRed else HighlightWhite
        )
    }
}
