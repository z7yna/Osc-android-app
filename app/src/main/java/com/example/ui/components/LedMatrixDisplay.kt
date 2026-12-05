package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CannonOriginVariant
import com.example.domain.SfcTerminal
import com.example.domain.Vector3I
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.ChromaticCyanEdge
import com.example.ui.theme.ColBlueDark
import com.example.ui.theme.ColBlueLight
import com.example.ui.theme.ColBrown
import com.example.ui.theme.ColGreen
import com.example.ui.theme.ColOrange
import com.example.ui.theme.ColRed
import com.example.ui.theme.ColYellow
import com.example.ui.theme.Crimson
import com.example.ui.theme.HighlightWhite
import com.example.ui.theme.LedBlueOn
import com.example.ui.theme.LedOrangeOn
import com.example.ui.theme.LedRedOff
import com.example.ui.theme.LedRedOn
import com.example.ui.theme.LiveRed
import com.example.ui.theme.LocalPopupMetrics
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MutedText
import com.example.ui.theme.OscMotion
import com.example.ui.theme.OscTextStyles
import com.example.ui.theme.RootLightRed
import com.example.ui.theme.Row1
import com.example.ui.theme.Row2
import com.example.ui.theme.Row3
import com.example.ui.theme.Row4
import com.example.ui.theme.Row5
import com.example.ui.theme.SecondaryText
import kotlin.math.min

private data class PunchCardBank(
    val code: String,
    val startCol: Int,
    val colCount: Int,
    val accent: Color
)

private val MK6_BANKS = listOf(
    PunchCardBank("CZ", startCol = 0, colCount = 3, accent = ColBlueDark),
    PunchCardBank("FZ", startCol = 3, colCount = 1, accent = ColBlueLight),
    PunchCardBank("Y", startCol = 4, colCount = 2, accent = ColGreen),
    PunchCardBank("FX", startCol = 6, colCount = 1, accent = ColYellow),
    PunchCardBank("CX", startCol = 7, colCount = 3, accent = ColOrange),
    PunchCardBank("PLD", startCol = 10, colCount = 1, accent = ColRed),
    PunchCardBank("KEY", startCol = 11, colCount = 2, accent = ColBrown)
)

private val MK6_BANK_BOUNDARY_COLS = intArrayOf(3, 4, 6, 7, 10, 11)

private val MK6_COLUMN_COLORS = listOf(
    ColBlueDark, ColBlueDark, ColBlueDark,
    ColBlueLight,
    ColGreen, ColGreen,
    ColYellow,
    ColOrange, ColOrange, ColOrange,
    ColRed,
    ColBrown, ColBrown
)

private val MK6_ROW_COLORS = listOf(Row1, Row2, Row3, Row4, Row5)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LedMatrixDisplay(
    binaryGrid: List<List<Int>>,
    sfcTerminal: SfcTerminal?,
    cannonVariant: CannonOriginVariant,
    isValid: Boolean,
    modifier: Modifier = Modifier,
    passcode: Int = 940,
    coarse: Vector3I = Vector3I(0, 0, 0),
    fine: Vector3I = Vector3I(0, 0, 0)
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val activeSfcTerminal = if (cannonVariant == CannonOriginVariant.OSC_SFC) sfcTerminal else null
    val isSfcDisplay = activeSfcTerminal != null

    val activeBits = remember(binaryGrid, activeSfcTerminal) {
        if (activeSfcTerminal != null) {
            activeSfcTerminal.orangeBits.count { it == 1 } + activeSfcTerminal.blueBits.count { it == 1 }
        } else {
            binaryGrid.sumOf { row -> row.count { it == 1 } }
        }
    }
    val totalBits = if (isSfcDisplay) 30 else 65

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("binary_punch_card_panel"),
        borderColor = if (isValid) Crimson else LiveRed,
        isHighlighted = true
    ) {
        // Instrument Header: Title + Bit Count Capsule + READY/ERROR Status
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedContent(
                targetState = cannonVariant == CannonOriginVariant.OSC_SFC,
                transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                label = "MatrixTitleTransition",
                modifier = Modifier.padding(end = 6.dp)
            ) { isSfcTitle ->
                Column {
                    Text(
                        text = if (isSfcTitle) {
                            "SFC DUAL-CHANNEL TERMINAL"
                        } else {
                            "BINARY PUNCH-CARD MATRIX (5×13)"
                        },
                        style = OscTextStyles.SectionTitle,
                        fontSize = if (metrics.isCompactWidth) 12.sp else OscTextStyles.SectionTitle.fontSize,
                        color = HighlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isSfcTitle) {
                            "DUAL 15-BIT MAGNITUDE CHANNELS"
                        } else {
                            "5×13 REDSTONE RELAY BANK · PUNCH MAP"
                        },
                        style = OscTextStyles.MicroLabel,
                        fontSize = if (metrics.isVeryNarrowWidth) 7.5.sp else 8.5.sp,
                        color = RootLightRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xD9050508))
                        .border(0.85.dp, RootLightRed.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$activeBits/$totalBits ON",
                        style = OscTextStyles.NumericCompact,
                        fontSize = 9.5.sp,
                        color = HighlightWhite
                    )
                }
                StatusBadge(isValid = isValid)
            }
        }

        AnimatedContent(
            targetState = isSfcDisplay,
            transitionSpec = { OscMotion.panelCrossfadeWithSize(reducedMotion) },
            label = "MatrixBodyTransition",
            modifier = Modifier.fillMaxWidth()
        ) { sfc ->
            if (sfc && sfcTerminal != null) {
                SfcTerminalDisplay(
                    sfcTerminal = sfcTerminal,
                    activeBits = activeBits
                )
            } else {
                Mk6GridDisplay(
                    binaryGrid = binaryGrid,
                    activeBits = activeBits,
                    passcode = passcode,
                    coarse = coarse,
                    fine = fine
                )
            }
        }
    }
}

/**
 * Single-Canvas GPU-friendly 5×13 Digital Binary Punch Card Chassis.
 * Renders logical redstone bank headers (CZ, FZ, Y, FX, CX, PLD, KEY), recessed dark glass sockets,
 * luminous glass-jewel active diodes, chromatic pin bars, and compact telemetry summary in one pass.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Mk6GridDisplay(
    binaryGrid: List<List<Int>>,
    activeBits: Int,
    passcode: Int,
    coarse: Vector3I,
    fine: Vector3I
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val revealAnim = remember(binaryGrid) { Animatable(if (reducedMotion) 1f else 0.15f) }
    LaunchedEffect(binaryGrid, reducedMotion) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            revealAnim.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f))
        }
    }

    val chassisShape = RoundedCornerShape(16.dp)
    val railLabelWidth = if (metrics.isVeryNarrowWidth) 16.dp else 20.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(chassisShape)
            .drawWithCache {
                val r = 16.dp.toPx()
                val cr = CornerRadius(r, r)
                val chassisBgBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xF5040407), Color(0xFA08080D), Color(0xFC040406))
                )
                val innerBevelBrush = Brush.verticalGradient(
                    colors = listOf(
                        AmoledBlack.copy(alpha = 0.75f),
                        Color.Transparent,
                        HighlightWhite.copy(alpha = 0.05f)
                    )
                )
                val rimBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.24f),
                        ChromaticCyanEdge.copy(alpha = 0.18f),
                        RootLightRed.copy(alpha = 0.32f)
                    )
                )
                val rimStroke = Stroke(width = 0.9.dp.toPx())
                onDrawBehind {
                    drawRoundRect(brush = chassisBgBrush, cornerRadius = cr)
                    drawRoundRect(brush = innerBevelBrush, cornerRadius = cr)
                    drawRoundRect(brush = rimBrush, cornerRadius = cr, style = rimStroke)
                }
            }
            .padding(
                horizontal = if (metrics.isCompactWidth) 8.dp else 11.dp,
                vertical = if (metrics.isCompactHeight) 9.dp else 11.dp
            )
    ) {
        // Logical Redstone Bank Header Strip (CZ · FZ · Y · FX · CX · PLD · KEY)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(railLabelWidth))
            Row(modifier = Modifier.weight(1f)) {
                MK6_BANKS.forEach { bank ->
                    Text(
                        text = bank.code,
                        style = OscTextStyles.MicroLabel.copy(
                            fontSize = if (metrics.isVeryNarrowWidth) 6.5.sp else 7.5.sp,
                            letterSpacing = 0.3.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = lerp(bank.accent, HighlightWhite, 0.45f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.weight(bank.colCount.toFloat())
                    )
                }
            }
            Spacer(modifier = Modifier.width(railLabelWidth))
        }

        // Unified Row Labels + 5×13 Diode Matrix Canvas
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val matrixWidth = (maxWidth - railLabelWidth * 2).coerceAtLeast(100.dp)
            val bulbSize = (matrixWidth / 16.5f).coerceIn(8.dp, 16.dp)
            val headerBarHeight = 4.dp
            val rowGap = if (metrics.isCompactHeight) 4.5.dp else 5.5.dp
            val verticalGap = 6.dp
            val totalRows = binaryGrid.size.coerceAtLeast(5)
            val canvasHeight: Dp = headerBarHeight * 2 + verticalGap * 2 + bulbSize * totalRows + rowGap * (totalRows - 1)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Row Rail Indices (R1..R5)
                Column(
                    modifier = Modifier
                        .width(railLabelWidth)
                        .height(canvasHeight)
                        .padding(vertical = headerBarHeight + verticalGap),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start
                ) {
                    for (rIdx in 0 until totalRows) {
                        Text(
                            text = "R${rIdx + 1}",
                            style = OscTextStyles.MicroLabel.copy(
                                fontSize = if (metrics.isVeryNarrowWidth) 6.5.sp else 7.5.sp,
                                letterSpacing = 0.sp
                            ),
                            color = MutedText,
                            maxLines = 1
                        )
                    }
                }

                // Single Batched 5×13 Matrix Diode Canvas
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(canvasHeight)
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 8f || h <= 8f) return@Canvas

                    val reveal = revealAnim.value.coerceIn(0f, 1f)
                    val colCount = MK6_COLUMN_COLORS.size // 13
                    val slotW = w / colCount.toFloat()
                    val bulbPx = min(bulbSize.toPx(), slotW * 0.78f)
                    val bulbR = bulbPx * 0.5f
                    val headerH = headerBarHeight.toPx()
                    val headerW = (slotW * 0.62f).coerceIn(5.dp.toPx(), 14.dp.toPx())
                    val vGapPx = verticalGap.toPx()
                    val rowGapPx = rowGap.toPx()
                    val barCorner = CornerRadius(headerH * 0.5f, headerH * 0.5f)
                    val diodeAreaTop = headerH + vGapPx * 0.5f
                    val diodeAreaBottom = h - headerH - vGapPx * 0.5f

                    fun colCenterX(colIdx: Int): Float = slotW * (colIdx + 0.5f)

                    // Subtle vertical hairline bank dividers between logical banks
                    val dividerWidth = 0.75.dp.toPx()
                    for (boundaryCol in MK6_BANK_BOUNDARY_COLS) {
                        val divX = slotW * boundaryCol
                        drawLine(
                            color = Color(0x18FFFFFF),
                            start = Offset(divX, diodeAreaTop),
                            end = Offset(divX, diodeAreaBottom),
                            strokeWidth = dividerWidth
                        )
                    }

                    // Subtle horizontal row guide tracks behind bulbs
                    var guideY = headerH + vGapPx + bulbR
                    for (rIdx in 0 until totalRows) {
                        drawLine(
                            color = Color(0x12FFFFFF),
                            start = Offset(slotW * 0.25f, guideY),
                            end = Offset(w - slotW * 0.25f, guideY),
                            strokeWidth = 0.6.dp.toPx()
                        )
                        guideY += bulbPx + rowGapPx
                    }

                    // Top Chromatic Pin Caps
                    for (c in MK6_COLUMN_COLORS.indices) {
                        val cx = colCenterX(c)
                        drawRoundRect(
                            color = MK6_COLUMN_COLORS[c].copy(alpha = 0.92f),
                            topLeft = Offset(cx - headerW * 0.5f, 0f),
                            size = Size(headerW, headerH),
                            cornerRadius = barCorner
                        )
                    }

                    // 5×13 Precision Glass Diodes
                    var yCursor = headerH + vGapPx
                    binaryGrid.forEach { row ->
                        row.forEachIndexed { colIdx, bit ->
                            if (colIdx < colCount) {
                                val cx = colCenterX(colIdx)
                                val cy = yCursor + bulbR
                                drawPrecisionDiode(
                                    center = Offset(cx, cy),
                                    radius = bulbR,
                                    onProgress = if (bit == 1) reveal else 0f,
                                    activeColor = LedRedOn,
                                    highlightCoreColor = RootLightRed,
                                    inactiveSocketColor = LedRedOff
                                )
                            }
                        }
                        yCursor += bulbPx + rowGapPx
                    }

                    // Bottom Chromatic Pin Caps
                    val bottomBarY = h - headerH
                    for (c in MK6_COLUMN_COLORS.indices) {
                        val cx = colCenterX(c)
                        drawRoundRect(
                            color = MK6_COLUMN_COLORS[c].copy(alpha = 0.92f),
                            topLeft = Offset(cx - headerW * 0.5f, bottomBarY),
                            size = Size(headerW, headerH),
                            cornerRadius = barCorner
                        )
                    }
                }

                // Right Row Hardware Mirror Ticks
                Canvas(
                    modifier = Modifier
                        .width(railLabelWidth)
                        .height(canvasHeight)
                ) {
                    val headerH = headerBarHeight.toPx()
                    val vGapPx = verticalGap.toPx()
                    val bulbPx = bulbSize.toPx()
                    val rowGapPx = rowGap.toPx()
                    val tickW = min(size.width * 0.48f, 8.dp.toPx())
                    val tickH = (bulbPx * 0.36f).coerceIn(3.dp.toPx(), 5.5.dp.toPx())
                    val tickCorner = CornerRadius(tickH * 0.5f, tickH * 0.5f)
                    val tickX = size.width - tickW
                    var tickY = headerH + vGapPx + (bulbPx - tickH) * 0.5f
                    for (rIdx in 0 until totalRows) {
                        val rowColor = MK6_ROW_COLORS.getOrElse(rIdx) { Row1 }
                        drawRoundRect(
                            color = rowColor,
                            topLeft = Offset(tickX, tickY),
                            size = Size(tickW, tickH),
                            cornerRadius = tickCorner
                        )
                        tickY += bulbPx + rowGapPx
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Instrument Summary Footer Strip (CODE · COARSE · FINE · ACTIVE BITS)
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xC8030305))
                .border(0.75.dp, Color(0x1EFFFFFF), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PunchCardFooterMetric(label = "KEY", value = "$passcode", accent = RootLightRed)
            PunchCardFooterMetric(label = "CRS", value = "${coarse.x}·${coarse.y}·${coarse.z}")
            PunchCardFooterMetric(label = "FINE", value = "${fine.x}·${fine.y}·${fine.z}")
            PunchCardFooterMetric(label = "NODES", value = "$activeBits/65")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SfcTerminalDisplay(
    sfcTerminal: SfcTerminal,
    activeBits: Int
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val revealAnim = remember(sfcTerminal) { Animatable(if (reducedMotion) 1f else 0.15f) }
    LaunchedEffect(sfcTerminal, reducedMotion) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            revealAnim.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f))
        }
    }

    val chassisShape = RoundedCornerShape(16.dp)
    val orangeActive = remember(sfcTerminal.orangeBits) { sfcTerminal.orangeBits.count { it == 1 } }
    val blueActive = remember(sfcTerminal.blueBits) { sfcTerminal.blueBits.count { it == 1 } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(chassisShape)
            .drawWithCache {
                val r = 16.dp.toPx()
                val cr = CornerRadius(r, r)
                val bgBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xF5040407), Color(0xFA08080D), Color(0xFC040406))
                )
                val rimBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.24f),
                        ChromaticCyanEdge.copy(alpha = 0.20f),
                        RootLightRed.copy(alpha = 0.30f)
                    )
                )
                val rimStroke = Stroke(width = 0.9.dp.toPx())
                onDrawBehind {
                    drawRoundRect(brush = bgBrush, cornerRadius = cr)
                    drawRoundRect(brush = rimBrush, cornerRadius = cr, style = rimStroke)
                }
            }
            .padding(if (metrics.isCompactWidth) 9.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SfcChannelBay(
            channelName = "ORANGE",
            channelValue = sfcTerminal.orange,
            bits = sfcTerminal.orangeBits,
            activeColor = LedOrangeOn,
            inactiveColor = Color(0xFF1A1006),
            revealProgress = revealAnim
        )

        SfcChannelBay(
            channelName = "BLUE",
            channelValue = sfcTerminal.blue,
            bits = sfcTerminal.blueBits,
            activeColor = LedBlueOn,
            inactiveColor = Color(0xFF08121E),
            revealProgress = revealAnim
        )

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xC8030305))
                .border(0.75.dp, Color(0x1EFFFFFF), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PunchCardFooterMetric(label = "O-BITS", value = "$orangeActive/15", accent = LedOrangeOn)
            PunchCardFooterMetric(label = "B-BITS", value = "$blueActive/15", accent = LedBlueOn)
            PunchCardFooterMetric(label = "TOTAL", value = "$activeBits/30 ON", accent = RootLightRed)
        }
    }
}

@Composable
private fun SfcChannelBay(
    channelName: String,
    channelValue: Int,
    bits: List<Int>,
    activeColor: Color,
    inactiveColor: Color,
    revealProgress: Animatable<Float, *>
) {
    val metrics = LocalPopupMetrics.current
    val isNegative = channelValue < 0

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC030305))
            .border(0.8.dp, activeColor.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .padding(horizontal = if (metrics.isCompactWidth) 8.dp else 10.dp, vertical = 8.dp)
    ) {
        val bulbSize = ((maxWidth - 16.dp) / 18.5f).coerceIn(8.dp, 15.dp)

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$channelName: $channelValue",
                    style = OscTextStyles.NumericCompact,
                    fontSize = if (metrics.isCompactWidth) 11.sp else 12.sp,
                    color = activeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (isNegative) "NEG (−)" else "POS (+)",
                        style = OscTextStyles.MicroLabel,
                        fontSize = 8.5.sp,
                        color = if (isNegative) RootLightRed else HighlightWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 15-bit nibble grouping header (14..12 | 11..8 | 7..4 | 3..0) matching 3+4+4+4 slots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                listOf("14..12" to 3f, "11..8" to 4f, "7..4" to 4f, "3..0" to 4f).forEach { (label, weight) ->
                    Text(
                        text = label,
                        style = OscTextStyles.MicroLabel.copy(
                            fontSize = if (metrics.isVeryNarrowWidth) 6.5.sp else 7.sp,
                            letterSpacing = 0.2.sp
                        ),
                        color = MutedText,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(weight)
                    )
                }
            }

            SfcChannelBitRowCanvas(
                bits = bits,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                bulbSize = bulbSize,
                revealProgress = revealProgress
            )
        }
    }
}

@Composable
private fun SfcChannelBitRowCanvas(
    bits: List<Int>,
    activeColor: Color,
    inactiveColor: Color,
    bulbSize: Dp,
    revealProgress: Animatable<Float, *>
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(bulbSize + 4.dp)
    ) {
        val count = bits.size
        if (count == 0 || size.width <= 4f) return@Canvas
        val slotW = size.width / count.toFloat()
        val bulbPx = min(bulbSize.toPx(), slotW * 0.80f)
        val r = bulbPx * 0.5f
        val cy = size.height * 0.5f
        val p = revealProgress.value.coerceIn(0f, 1f)

        // Subtle nibble dividers after bit indices 2, 6, 10 (separating 3 | 4 | 4 | 4 bits)
        for (boundary in intArrayOf(3, 7, 11)) {
            if (boundary < count) {
                val divX = slotW * boundary
                drawLine(
                    color = Color(0x20FFFFFF),
                    start = Offset(divX, 1.dp.toPx()),
                    end = Offset(divX, size.height - 1.dp.toPx()),
                    strokeWidth = 0.75.dp.toPx()
                )
            }
        }

        bits.forEachIndexed { idx, bit ->
            val cx = slotW * (idx + 0.5f)
            drawPrecisionDiode(
                center = Offset(cx, cy),
                radius = r,
                onProgress = if (bit == 1) p else 0f,
                activeColor = activeColor,
                highlightCoreColor = HighlightWhite,
                inactiveSocketColor = inactiveColor
            )
        }
    }
}

@Composable
private fun PunchCardFooterMetric(
    label: String,
    value: String,
    accent: Color = HighlightWhite
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$label ",
            style = OscTextStyles.MicroLabel,
            fontSize = 8.sp,
            color = MutedText
        )
        Text(
            text = value,
            style = OscTextStyles.NumericCompact,
            fontSize = 10.sp,
            color = accent
        )
    }
}

private fun DrawScope.drawPrecisionDiode(
    center: Offset,
    radius: Float,
    onProgress: Float,
    activeColor: Color,
    highlightCoreColor: Color,
    inactiveSocketColor: Color
) {
    if (radius <= 0.6f) return

    // Recessed dark glass socket base
    drawCircle(
        color = Color(0xFF07070A),
        radius = radius * 1.04f,
        center = center
    )

    if (onProgress > 0.02f) {
        // Luminous outer halo
        drawCircle(
            color = activeColor.copy(alpha = 0.26f * onProgress),
            radius = radius * 1.44f,
            center = center
        )
        // Rich active diode jewel body
        drawCircle(
            color = lerp(inactiveSocketColor, activeColor, onProgress),
            radius = radius * 0.94f,
            center = center
        )
        // Soft luminous inner core
        drawCircle(
            color = lerp(activeColor, highlightCoreColor, onProgress * 0.78f),
            radius = radius * 0.54f,
            center = center
        )
        // Specular jewel catchlight
        drawCircle(
            color = HighlightWhite.copy(alpha = 0.90f * onProgress),
            radius = (radius * 0.21f).coerceAtLeast(1f),
            center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f)
        )
    } else {
        // Recessed inactive socket lens + cathode center pin
        drawCircle(
            color = inactiveSocketColor,
            radius = radius * 0.92f,
            center = center
        )
        drawCircle(
            color = Color(0x28FFFFFF),
            radius = (radius * 0.24f).coerceAtLeast(0.8f),
            center = center
        )
    }

    // Crisp rim bevel
    drawCircle(
        color = lerp(Color(0x24FFFFFF), HighlightWhite.copy(alpha = 0.72f), onProgress),
        radius = (radius * 0.94f - 0.4.dp.toPx()).coerceAtLeast(0.5f),
        center = center,
        style = Stroke(width = 0.85.dp.toPx())
    )
}
