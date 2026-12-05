package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CalculationResult
import com.example.domain.CannonOriginVariant
import com.example.domain.FireMode
import com.example.ui.FireControlUiState
import com.example.ui.components.*
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ResultsScreen(
    state: FireControlUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistory: () -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    sharedScope: SharedTransitionScope? = null,
    screenVisibilityScope: AnimatedVisibilityScope? = null,
    onScrollProgressChanged: (Float) -> Unit = {}
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val context = LocalContext.current

    BackHandler {
        onBack()
    }

    val result = state.calculationResult
    if (result == null) {
        // Safe non-empty fallback prevents any black screen if result is ever null
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(metrics.horizontalPadding),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                isHighlighted = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "NO ACTIVE FIRING SOLUTION",
                        style = OscTextStyles.SectionTitle,
                        color = HighlightWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Return to the input console to calculate coordinates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    GlassActionButton(
                        text = "RETURN TO INPUTS",
                        onClick = onBack,
                        isPrimaryRed = true,
                        modifier = Modifier.testTag("fallback_return_inputs_button")
                    )
                }
            }
        }
        return
    }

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

    // Hero & secondary shared cards stay opaque from frame 0; lower telemetry cascades smoothly
    var revealedStep by remember(result, reducedMotion) {
        mutableIntStateOf(if (reducedMotion) 6 else 2)
    }
    LaunchedEffect(result, reducedMotion) {
        if (reducedMotion) {
            revealedStep = 6
        } else {
            revealedStep = 2
            for (step in 3..6) {
                delay(38L)
                revealedStep = step
            }
        }
    }

    var isCopied by remember { mutableStateOf(false) }
    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(1800L)
            isCopied = false
        }
    }

    val copySolutionToClipboard = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val isSfc = state.cannonVariant == CannonOriginVariant.OSC_SFC
        val text = if (isSfc && result.sfcTerminal != null) {
            """
            Target: ${state.targetName}
            Coordinates: X:${state.target.x.toInt()} Y:${state.target.y.toInt()} Z:${state.target.z.toInt()}
            Cannon: OSC SFC
            Payload Size: ${state.nukeSize}
            Orange Channel: ${result.sfcTerminal.orange}
            Blue Channel: ${result.sfcTerminal.blue}
            Distance: ${"%.1f".format(result.distance)} blocks
            Azimuth: ${"%.1f".format(result.azimuthDegrees)}°
            Total Time: ${result.timeEstimate}
            -------------------------
            Payload TNT: ${result.tntRequirements.payloadTnt} (${result.tntRequirements.payloadDescription})
            Acceleration TNT: ${result.tntRequirements.accelTnt} (X:${result.tntRequirements.accelX} Y:${result.tntRequirements.accelY} Z:${result.tntRequirements.accelZ})
            Total Mission TNT: ${result.tntRequirements.totalTnt} (${result.tntRequirements.stacksBreakdown})
            """.trimIndent()
        } else {
            val sizeOrDepth = if (state.fireMode == FireMode.NUKE)
                "Nuke Size: ${state.nukeSize}"
            else
                "Stab Depth: ${state.stabDepth}"
            val magazineLine = if (state.cannonVariant == CannonOriginVariant.OSC_MK6) {
                "\n            Magazine Slot: ${state.magazineSlot}"
            } else {
                ""
            }

            """
            Target: ${state.targetName}
            Coordinates: X:${state.target.x.toInt()} Y:${state.target.y.toInt()} Z:${state.target.z.toInt()}
            Cannon: ${state.cannonVariant.displayName}
            Fire Mode: ${state.fireMode.displayName}
            $sizeOrDepth$magazineLine
            Coarse: X:${result.coarse.x} Y:${result.coarse.y} Z:${result.coarse.z}
            Fine: X:${result.fine.x} Y:${result.fine.y} Z:${result.fine.z}
            Passcode: ${state.passcode}
            Nether Coords: X:${result.netherPos.x.toInt()} Y:${result.netherPos.y.toInt()} Z:${result.netherPos.z.toInt()}
            Distance: ${"%.1f".format(result.distance)} blocks
            Azimuth: ${"%.1f".format(result.azimuthDegrees)}°
            Total Time: ${result.timeEstimate}
            -------------------------
            Payload TNT: ${result.tntRequirements.payloadTnt} (${result.tntRequirements.payloadDescription})
            Acceleration TNT: ${result.tntRequirements.accelTnt} (X:${result.tntRequirements.accelX} Y:${result.tntRequirements.accelY} Z:${result.tntRequirements.accelZ})
            Total Mission TNT: ${result.tntRequirements.totalTnt} (${result.tntRequirements.stacksBreakdown})
            """.trimIndent()
        }

        val clip = ClipData.newPlainText("OSC Firing Solution", text)
        clipboard.setPrimaryClip(clip)
        isCopied = true
        Toast.makeText(context, "Firing solution copied to clipboard!", Toast.LENGTH_SHORT).show()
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
                .padding(top = 12.dp, bottom = 44.dp)
        ) {
            // Optical Glass Top Action Bar (shared nav pill + shared history orb + morphing primary orb)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (metrics.isCompactWidth) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(0.95f)) {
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
                            .testTag("back_to_inputs_button"),
                        leadingIcon = {
                            val vh = LocalVisualHapticState.current
                            val arrowNudgeState = animateFloatAsState(
                                targetValue = if (vh?.isPressedState == true && !vh.reducedMotion) -3.0f else 0f,
                                animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessHigh),
                                label = "ResultsBackArrowNudge"
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Return to Inputs",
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

                HeaderHistoryButton(
                    count = state.history.size,
                    onClick = onOpenHistory,
                    testTagName = "results_history_button",
                    modifier = Modifier.oscSharedBounds(
                        key = OscSharedKeys.HISTORY_ORB,
                        sharedScope = sharedScope,
                        visibilityScope = screenVisibilityScope,
                        clipShape = CircleShape,
                        zIndexInOverlay = 2.1f,
                        useScaleToBounds = false
                    )
                )

                Box(modifier = Modifier.weight(1.25f)) {
                    GlassActionButton(
                        text = when {
                            isCopied -> "COPIED"
                            metrics.isVeryNarrowWidth -> "COPY"
                            else -> "COPY SOLUTION"
                        },
                        onClick = copySolutionToClipboard,
                        isPrimaryRed = true,
                        modifier = Modifier
                            .oscSharedBounds(
                                key = OscSharedKeys.PRIMARY_ORB,
                                sharedScope = sharedScope,
                                visibilityScope = screenVisibilityScope,
                                clipShape = RoundedCornerShape(16.dp),
                                zIndexInOverlay = 2.1f
                            )
                            .testTag("copy_solution_button"),
                        leadingIcon = {
                            val vh = LocalVisualHapticState.current
                            val copyLiftState = animateFloatAsState(
                                targetValue = if (vh?.isPressedState == true && !vh.reducedMotion) -1.5f else 0f,
                                animationSpec = spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessHigh),
                                label = "CopyIconLift"
                            )
                            AnimatedContent(
                                targetState = isCopied,
                                transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                                label = "CopyIconState"
                            ) { copied ->
                                Icon(
                                    imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = if (copied) "Copied" else "Copy Solution",
                                    tint = if (copied) StatusReadyGreen else HighlightWhite,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer {
                                            translationY = copyLiftState.value.dp.toPx()
                                        }
                                )
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 8.dp else 12.dp))

            // Compact Optical Solution Identity Bar bridging Input header emblem, title & mode capsule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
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
                        modifier = Modifier.oscSharedBounds(
                            key = OscSharedKeys.HEADER_TITLE,
                            sharedScope = sharedScope,
                            visibilityScope = screenVisibilityScope,
                            zIndexInOverlay = 2f
                        )
                    ) {
                        Text(
                            text = "FIRING SOLUTION",
                            style = OscTextStyles.SectionTitle,
                            color = HighlightWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${"%,.1f".format(result.distance)}m · AZM ${"%.1f".format(result.azimuthDegrees)}° · ${result.timeEstimate}",
                            style = OscTextStyles.MicroLabel,
                            fontSize = 8.5.sp,
                            color = LiveRed,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val variantSummary = if (state.cannonVariant == CannonOriginVariant.OSC_SFC) {
                    "${state.cannonVariant.displayName.uppercase()} · ${state.nukeSize}B"
                } else {
                    "${state.cannonVariant.displayName.uppercase()} · ${state.fireMode.id.uppercase()}"
                }

                Box(
                    modifier = Modifier
                        .oscSharedBounds(
                            key = OscSharedKeys.MODE_CAPSULE,
                            sharedScope = sharedScope,
                            visibilityScope = screenVisibilityScope,
                            clipShape = RoundedCornerShape(12.dp),
                            zIndexInOverlay = 1.6f
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xE6520718), Color(0xEB27020A))
                            )
                        )
                        .border(0.9.dp, LiveRed.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = variantSummary,
                        style = OscTextStyles.MicroLabel,
                        fontSize = if (metrics.isVeryNarrowWidth) 8.sp else 9.sp,
                        color = HighlightWhite,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            // 1. Primary Results Panel: Binary Punch-Card Matrix / SFC Dual-Channel Terminal (Shared Hero Container)
            LedMatrixDisplay(
                binaryGrid = result.binaryGrid,
                sfcTerminal = result.sfcTerminal,
                cannonVariant = state.cannonVariant,
                isValid = state.validationResult.isValid,
                passcode = state.passcode,
                coarse = result.coarse,
                fine = result.fine,
                modifier = Modifier.oscSharedBounds(
                    key = OscSharedKeys.HERO_CARD,
                    sharedScope = sharedScope,
                    visibilityScope = screenVisibilityScope,
                    clipShape = RoundedCornerShape(22.dp),
                    zIndexInOverlay = 1.2f,
                    useCropScaleToBounds = true
                )
            )

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            // 2. Mission Timing Breakdown (Shared Secondary Container)
            FlightTimingCard(
                result = result,
                modifier = Modifier
                    .testTag("mission_timing_panel")
                    .oscSharedBounds(
                        key = OscSharedKeys.SECONDARY_CARD,
                        sharedScope = sharedScope,
                        visibilityScope = screenVisibilityScope,
                        clipShape = RoundedCornerShape(22.dp),
                        zIndexInOverlay = 1f,
                        useCropScaleToBounds = true
                    )
            )

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            // 3. Mechanical Adjustment (Mk6 & MS)
            AnimatedVisibility(
                visible = state.cannonVariant != CannonOriginVariant.OSC_SFC,
                enter = OscMotion.sectionExpandEnter(reducedMotion),
                exit = OscMotion.sectionExpandExit(reducedMotion)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    StaggeredGlassBlock(stepIndex = 3, revealedStep = revealedStep, reducedMotion = reducedMotion) {
                        FiringParametersCard(
                            result = result,
                            modifier = Modifier.testTag("mechanical_adjustments_panel")
                        )
                    }
                    Spacer(modifier = Modifier.height(metrics.sectionSpacing))
                }
            }

            // 4. TNT Munitions Requirements
            StaggeredGlassBlock(stepIndex = 4, revealedStep = revealedStep, reducedMotion = reducedMotion) {
                TntMunitionsCard(
                    result = result,
                    cannonVariant = state.cannonVariant,
                    modifier = Modifier.testTag("tnt_munitions_panel")
                )
            }

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            // 5. Tactical Azimuth & Alignment Radar Schematic
            StaggeredGlassBlock(stepIndex = 5, revealedStep = revealedStep, reducedMotion = reducedMotion) {
                OscSchematicCanvas(
                    origin = state.origin,
                    target = state.target,
                    result = result
                )
            }

            Spacer(modifier = Modifier.height(metrics.sectionSpacing))

            // 6. Telemetry & Nether Link + New Calculation Control
            StaggeredGlassBlock(stepIndex = 6, revealedStep = revealedStep, reducedMotion = reducedMotion) {
                Column {
                    TelemetryCard(
                        result = result,
                        modifier = Modifier.testTag("telemetry_panel")
                    )

                    Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 14.dp else 22.dp))

                    GlassActionButton(
                        text = "NEW CALCULATION",
                        onClick = onBack,
                        isPrimaryRed = true,
                        modifier = Modifier.testTag("new_calculation_button"),
                        leadingIcon = {
                            val vh = LocalVisualHapticState.current
                            val spinDegState = animateFloatAsState(
                                targetValue = if (vh?.isPressedState == true && !vh.reducedMotion) 42f else 0f,
                                animationSpec = spring(dampingRatio = 0.54f, stiffness = Spring.StiffnessMedium),
                                label = "RefreshSpin"
                            )
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = HighlightWhite,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer {
                                        rotationZ = spinDegState.value
                                    }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StaggeredGlassBlock(
    stepIndex: Int,
    revealedStep: Int,
    reducedMotion: Boolean,
    content: @Composable () -> Unit
) {
    val isShown = reducedMotion || revealedStep >= stepIndex
    val progressState = animateFloatAsState(
        targetValue = if (isShown) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(90)
        } else {
            spring(dampingRatio = 0.84f, stiffness = 360f)
        },
        label = "ResultsStaggerReveal_$stepIndex"
    )

    Box(
        modifier = Modifier.graphicsLayer {
            val p = progressState.value.coerceIn(0f, 1f)
            alpha = p
            if (!reducedMotion) {
                translationY = (1f - p) * 16.dp.toPx()
                val s = 0.975f + 0.025f * p
                scaleX = s
                scaleY = s
            }
        }
    ) {
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TntMunitionsCard(
    result: CalculationResult,
    cannonVariant: CannonOriginVariant,
    modifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    val tnt = result.tntRequirements
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        isHighlighted = true
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Icon(
                    imageVector = Icons.Default.LocalFireDepartment,
                    contentDescription = null,
                    tint = LiveRed,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "TNT MUNITIONS REQUIRED",
                    style = OscTextStyles.SectionTitle,
                    color = HighlightWhite
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x38FF1744))
                    .border(0.9.dp, LiveRed.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${"%,d".format(tnt.totalTnt)} TNT",
                    style = OscTextStyles.NumericCompact,
                    fontSize = 11.sp,
                    color = HighlightWhite
                )
            }
        }

        val accelSubtitle = if (cannonVariant == CannonOriginVariant.OSC_SFC) {
            "O: ${tnt.accelX} · B: ${tnt.accelZ}"
        } else {
            "X:${tnt.accelX}  Y:${tnt.accelY}  Z:${tnt.accelZ}"
        }

        if (metrics.isVeryNarrowWidth) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RecessedMetricCard(
                    title = "PAYLOAD TNT",
                    value = "%,d".format(tnt.payloadTnt),
                    subtitle = tnt.payloadDescription,
                    accentColor = HighlightWhite,
                    modifier = Modifier.fillMaxWidth()
                )
                RecessedMetricCard(
                    title = "PROPEL / ACCEL",
                    value = "%,d".format(tnt.accelTnt),
                    subtitle = accelSubtitle,
                    accentColor = LiveRed,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RecessedMetricCard(
                    title = "PAYLOAD TNT",
                    value = "%,d".format(tnt.payloadTnt),
                    subtitle = tnt.payloadDescription,
                    accentColor = HighlightWhite,
                    modifier = Modifier.weight(1f)
                )
                RecessedMetricCard(
                    title = "PROPEL / ACCEL",
                    value = "%,d".format(tnt.accelTnt),
                    subtitle = accelSubtitle,
                    accentColor = LiveRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xCC040406))
                .border(0.8.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "INVENTORY STACKS",
                style = OscTextStyles.MicroLabel,
                color = SecondaryText
            )
            Text(
                text = tnt.stacksBreakdown,
                style = OscTextStyles.NumericCompact,
                fontSize = 12.sp,
                color = HighlightWhite
            )
        }
    }
}

@Composable
private fun RecessedMetricCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xEB040406), Color(0xDF0A0A0E))
                )
            )
            .border(0.9.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Column {
            Text(
                text = title,
                style = OscTextStyles.MicroLabel,
                fontSize = 9.sp,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            AnimatedContent(
                targetState = value,
                transitionSpec = { OscMotion.numericTickTransition(reducedMotion) },
                label = "MetricValueTick"
            ) { animatedValue ->
                Text(
                    text = animatedValue,
                    style = OscTextStyles.NumericHero,
                    color = HighlightWhite
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = OscTextStyles.NumericCompact,
                fontSize = 10.sp,
                color = SecondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiringParametersCard(
    result: CalculationResult,
    modifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    val axisSpacing = if (metrics.isCompactWidth) 8.dp else 16.dp

    GlassCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "MECHANICAL ADJUSTMENTS",
            style = OscTextStyles.SectionTitle,
            color = HighlightWhite,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // Coarse Row
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xCC040406))
                .border(0.9.dp, HighlightWhite.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                .padding(horizontal = if (metrics.isCompactWidth) 10.dp else 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "COARSE",
                style = OscTextStyles.MicroLabel,
                color = HighlightWhite,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(axisSpacing)) {
                AxisValue("X", result.coarse.x.toString())
                AxisValue("Y", result.coarse.y.toString())
                AxisValue("Z", result.coarse.z.toString())
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Fine Row
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xCC040406))
                .border(0.9.dp, LiveRed.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(horizontal = if (metrics.isCompactWidth) 10.dp else 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "FINE",
                style = OscTextStyles.MicroLabel,
                color = LiveRed,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(axisSpacing)) {
                AxisValue("X", result.fine.x.toString())
                AxisValue("Y", result.fine.y.toString())
                AxisValue("Z", result.fine.z.toString())
            }
        }
    }
}

@Composable
private fun AxisValue(axis: String, value: String) {
    val metrics = LocalPopupMetrics.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$axis ",
            style = OscTextStyles.MicroLabel,
            color = SecondaryText
        )
        Text(
            text = value,
            style = OscTextStyles.NumericInput.copy(
                fontSize = if (metrics.isCompactWidth) 13.5.sp else 15.sp
            ),
            color = HighlightWhite
        )
    }
}

@Composable
private fun FlightTimingCard(
    result: CalculationResult,
    modifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "MISSION TIMING",
            style = OscTextStyles.SectionTitle,
            color = HighlightWhite,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (metrics.isVeryNarrowWidth) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TimeMetricBox(
                    label = "TOTAL TIME",
                    time = result.timeEstimate,
                    color = LiveRed,
                    modifier = Modifier.fillMaxWidth()
                )
                TimeMetricBox(
                    label = "PAYLOAD BUILD",
                    time = result.timeBreakdown.payloadBuilding,
                    color = HighlightWhite,
                    modifier = Modifier.fillMaxWidth()
                )
                TimeMetricBox(
                    label = "ACCELERATION",
                    time = result.timeBreakdown.acceleration,
                    color = SecondaryText,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeMetricBox(
                    label = "TOTAL TIME",
                    time = result.timeEstimate,
                    color = LiveRed,
                    modifier = Modifier.weight(1f)
                )
                TimeMetricBox(
                    label = "PAYLOAD BUILD",
                    time = result.timeBreakdown.payloadBuilding,
                    color = HighlightWhite,
                    modifier = Modifier.weight(1f)
                )
                TimeMetricBox(
                    label = "ACCELERATION",
                    time = result.timeBreakdown.acceleration,
                    color = SecondaryText,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TimeMetricBox(
    label: String,
    time: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC040406))
            .border(0.9.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = OscTextStyles.MicroLabel,
                fontSize = 8.5.sp,
                color = SecondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = time,
                style = OscTextStyles.NumericCompact,
                fontSize = 13.sp,
                color = color
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelemetryCard(
    result: CalculationResult,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "TELEMETRY & NETHER LINK",
            style = OscTextStyles.SectionTitle,
            color = HighlightWhite,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.padding(end = 8.dp)) {
                Text(
                    text = "NETHER CANNON COORDS",
                    style = OscTextStyles.MicroLabel,
                    color = SecondaryText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "X ${result.netherPos.x.toInt()} · Y ${result.netherPos.y.toInt()} · Z ${result.netherPos.z.toInt()}",
                    style = OscTextStyles.NumericCompact,
                    color = HighlightWhite
                )
            }

            Column {
                Text(
                    text = "TARGET DISTANCE",
                    style = OscTextStyles.MicroLabel,
                    color = SecondaryText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${"%,.1f".format(result.distance)} m",
                    style = OscTextStyles.NumericCompact,
                    color = LiveRed
                )
            }
        }
    }
}
