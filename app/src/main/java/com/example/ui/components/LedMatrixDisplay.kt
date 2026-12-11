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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CannonOriginVariant
import com.example.domain.SfcTerminal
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
import com.example.ui.theme.OscMotion
import com.example.ui.theme.OscTextStyles
import com.example.ui.theme.RootLightRed
import com.example.ui.theme.Row1
import com.example.ui.theme.Row2
import com.example.ui.theme.Row3
import com.example.ui.theme.Row4
import com.example.ui.theme.Row5
import kotlin.math.min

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
    modifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val activeSfcTerminal = if (cannonVariant == CannonOriginVariant.OSC_SFC) sfcTerminal else null
    val isSfcDisplay = activeSfcTerminal != null

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("binary_punch_card_panel"),
        borderColor = if (isValid) Crimson else LiveRed,
        isHighlighted = true
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedContent(
                targetState = isSfcDisplay,
                transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                label = "MatrixTitleTransition",
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = 6.dp)
            ) { sfcTitle ->
                Text(
                    text = if (sfcTitle) {
                        "SFC DUAL-CHANNEL TERMINAL"
                    } else {
                        "BINARY PUNCH CARD (5×13)"
                    },
                    style = OscTextStyles.SectionTitle,
                    fontSize = if (metrics.isCompactWidth) 12.sp else OscTextStyles.SectionTitle.fontSize,
                    color = HighlightWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            StatusBadge(isValid = isValid)
        }

        AnimatedContent(
            targetState = isSfcDisplay,
            transitionSpec = { OscMotion.panelCrossfadeWithSize(reducedMotion) },
            label = "MatrixBodyTransition",
            modifier = Modifier.fillMaxWidth()
        ) { sfc ->
            if (sfc && activeSfcTerminal != null) {
                SfcTerminalDisplay(sfcTerminal = activeSfcTerminal)
            } else {
                Mk6GridDisplay(binaryGrid = binaryGrid)
            }
        }
    }
}

/**
 * Clean circular-LED 5×13 Binary Punch Card rendered in a single batched Canvas pass:
 * - Rounded obsidian Liquid Glass recessed well
 * - Top & bottom 13 chromatic pin bars
 * - 5×13 clean circular precision diodes (bright red lens core + dark obsidian sockets)
 * - Right-hand circular row color indicators aligned with each row
 */
@Composable
private fun Mk6GridDisplay(
    binaryGrid: List<List<Int>>
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val revealAnim = remember(binaryGrid) { Animatable(if (reducedMotion) 1f else 0.18f) }
    LaunchedEffect(binaryGrid, reducedMotion) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            revealAnim.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f))
        }
    }

    val wellShape = RoundedCornerShape(18.dp)
    val rowIndicatorWidth = if (metrics.isVeryNarrowWidth) 14.dp else 18.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(wellShape)
            .drawWithCache {
                val r = 18.dp.toPx()
                val cr = CornerRadius(r, r)
                val chassisBgBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xF5040407), Color(0xFA07070B), Color(0xFC030305))
                )
                val innerDepthBrush = Brush.verticalGradient(
                    colors = listOf(
                        AmoledBlack.copy(alpha = 0.72f),
                        Color.Transparent,
                        HighlightWhite.copy(alpha = 0.04f)
                    )
                )
                val rimBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.24f),
                        ChromaticCyanEdge.copy(alpha = 0.16f),
                        RootLightRed.copy(alpha = 0.34f)
                    )
                )
                val rimStroke = Stroke(width = 0.9.dp.toPx())
                onDrawBehind {
                    drawRoundRect(brush = chassisBgBrush, cornerRadius = cr)
                    drawRoundRect(brush = innerDepthBrush, cornerRadius = cr)
                    drawRoundRect(brush = rimBrush, cornerRadius = cr, style = rimStroke)
                }
            }
            .padding(
                horizontal = if (metrics.isCompactWidth) 9.dp else 12.dp,
                vertical = if (metrics.isCompactHeight) 10.dp else 13.dp
            )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val matrixWidth = (maxWidth - rowIndicatorWidth - 6.dp).coerceAtLeast(100.dp)
            val bulbSize = (matrixWidth / 15.8f).coerceIn(8.dp, 17.dp)
            val pinBarHeight = if (metrics.isCompactHeight) 3.5.dp else 4.dp
            val rowGap = if (metrics.isCompactHeight) 5.dp else 6.5.dp
            val pinGap = if (metrics.isCompactHeight) 6.dp else 8.dp
            val totalRows = binaryGrid.size.coerceAtLeast(5)
            val canvasHeight: Dp = pinBarHeight * 2 + pinGap * 2 + bulbSize * totalRows + rowGap * (totalRows - 1)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Main 5×13 circular diode field + top/bottom chromatic pin bars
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
                    val pinH = pinBarHeight.toPx()
                    val pinW = (slotW * 0.64f).coerceIn(5.dp.toPx(), 14.dp.toPx())
                    val pinGapPx = pinGap.toPx()
                    val rowGapPx = rowGap.toPx()
                    val pinCorner = CornerRadius(pinH * 0.5f, pinH * 0.5f)

                    fun colCenterX(colIdx: Int): Float = slotW * (colIdx + 0.5f)

                    // Top chromatic pin bars
                    for (c in MK6_COLUMN_COLORS.indices) {
                        val cx = colCenterX(c)
                        drawRoundRect(
                            color = MK6_COLUMN_COLORS[c].copy(alpha = 0.94f),
                            topLeft = Offset(cx - pinW * 0.5f, 0f),
                            size = Size(pinW, pinH),
                            cornerRadius = pinCorner
                        )
                    }

                    // 5×13 circular precision LEDs
                    var yCursor = pinH + pinGapPx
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

                    // Mirrored bottom chromatic pin bars
                    val bottomPinY = h - pinH
                    for (c in MK6_COLUMN_COLORS.indices) {
                        val cx = colCenterX(c)
                        drawRoundRect(
                            color = MK6_COLUMN_COLORS[c].copy(alpha = 0.94f),
                            topLeft = Offset(cx - pinW * 0.5f, bottomPinY),
                            size = Size(pinW, pinH),
                            cornerRadius = pinCorner
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Clean right-hand circular row indicators
                Canvas(
                    modifier = Modifier
                        .width(rowIndicatorWidth)
                        .height(canvasHeight)
                ) {
                    val pinH = pinBarHeight.toPx()
                    val pinGapPx = pinGap.toPx()
                    val bulbPx = bulbSize.toPx()
                    val rowGapPx = rowGap.toPx()
                    val dotR = (min(size.width * 0.36f, bulbPx * 0.36f)).coerceIn(3.dp.toPx(), 5.5.dp.toPx())
                    val dotCx = size.width - dotR - 1.dp.toPx()
                    var cy = pinH + pinGapPx + bulbPx * 0.5f

                    for (rIdx in 0 until totalRows) {
                        val rowColor = MK6_ROW_COLORS.getOrElse(rIdx) { Row1 }
                        drawCircle(
                            color = rowColor.copy(alpha = 0.25f),
                            radius = dotR * 1.35f,
                            center = Offset(dotCx, cy)
                        )
                        drawCircle(
                            color = rowColor,
                            radius = dotR,
                            center = Offset(dotCx, cy)
                        )
                        drawCircle(
                            color = HighlightWhite.copy(alpha = 0.55f),
                            radius = dotR,
                            center = Offset(dotCx, cy),
                            style = Stroke(width = 0.75.dp.toPx())
                        )
                        cy += bulbPx + rowGapPx
                    }
                }
            }
        }
    }
}

@Composable
private fun SfcTerminalDisplay(
    sfcTerminal: SfcTerminal
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current
    val revealAnim = remember(sfcTerminal) { Animatable(if (reducedMotion) 1f else 0.18f) }
    LaunchedEffect(sfcTerminal, reducedMotion) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            revealAnim.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f))
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeight) 8.dp else 10.dp)
    ) {
        SfcChannelStrip(
            channelName = "ORANGE",
            channelValue = sfcTerminal.orange,
            bits = sfcTerminal.orangeBits,
            activeColor = LedOrangeOn,
            inactiveColor = Color(0xFF1A1006),
            revealProgress = revealAnim
        )

        SfcChannelStrip(
            channelName = "BLUE",
            channelValue = sfcTerminal.blue,
            bits = sfcTerminal.blueBits,
            activeColor = LedBlueOn,
            inactiveColor = Color(0xFF08121E),
            revealProgress = revealAnim
        )
    }
}

@Composable
private fun SfcChannelStrip(
    channelName: String,
    channelValue: Int,
    bits: List<Int>,
    activeColor: Color,
    inactiveColor: Color,
    revealProgress: Animatable<Float, *>
) {
    val metrics = LocalPopupMetrics.current
    val isNegative = channelValue < 0
    val stripShape = RoundedCornerShape(16.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(stripShape)
            .background(Color(0xD8040407))
            .border(0.9.dp, activeColor.copy(alpha = 0.34f), stripShape)
            .padding(
                horizontal = if (metrics.isCompactWidth) 10.dp else 12.dp,
                vertical = if (metrics.isCompactHeight) 8.dp else 10.dp
            )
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
                    fontSize = if (metrics.isCompactWidth) 11.5.sp else 12.5.sp,
                    color = activeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (isNegative) "NEG (−)" else "POS (+)",
                    style = OscTextStyles.MicroLabel,
                    fontSize = 8.5.sp,
                    color = if (isNegative) RootLightRed else HighlightWhite
                )
            }

            Spacer(modifier = Modifier.height(if (metrics.isCompactHeight) 6.dp else 8.dp))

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

    // Dark obsidian recessed socket rim
    drawCircle(
        color = Color(0xFF07070A),
        radius = radius * 1.05f,
        center = center
    )

    if (onProgress > 0.02f) {
        // Subtle optical glow aura
        drawCircle(
            color = activeColor.copy(alpha = 0.28f * onProgress),
            radius = radius * 1.44f,
            center = center
        )
        // Saturated active circular LED body
        drawCircle(
            color = lerp(inactiveSocketColor, activeColor, onProgress),
            radius = radius * 0.94f,
            center = center
        )
        // Luminous inner center core
        drawCircle(
            color = lerp(activeColor, highlightCoreColor, onProgress * 0.72f),
            radius = radius * 0.52f,
            center = center
        )
        // Crisp glass specular catchlight
        drawCircle(
            color = HighlightWhite.copy(alpha = 0.88f * onProgress),
            radius = (radius * 0.21f).coerceAtLeast(1f),
            center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f)
        )
    } else {
        // Dark obsidian off socket lens
        drawCircle(
            color = inactiveSocketColor,
            radius = radius * 0.92f,
            center = center
        )
        drawCircle(
            color = Color(0x24FFFFFF),
            radius = (radius * 0.22f).coerceAtLeast(0.8f),
            center = center
        )
    }

    // Precision circular bevel ring
    drawCircle(
        color = lerp(Color(0x26FFFFFF), HighlightWhite.copy(alpha = 0.72f), onProgress),
        radius = (radius * 0.94f - 0.4.dp.toPx()).coerceAtLeast(0.5f),
        center = center,
        style = Stroke(width = 0.85.dp.toPx())
    )
}
