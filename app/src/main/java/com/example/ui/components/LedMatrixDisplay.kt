package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CannonOriginVariant
import com.example.domain.SfcTerminal
import com.example.ui.theme.*
import kotlin.math.min

@Composable
fun LedMatrixDisplay(
    binaryGrid: List<List<Int>>,
    sfcTerminal: SfcTerminal?,
    cannonVariant: CannonOriginVariant,
    isValid: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val isSfcDisplay = cannonVariant == CannonOriginVariant.OSC_SFC && sfcTerminal != null

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("binary_punch_card_panel"),
        borderColor = if (isValid) Crimson else LiveRed,
        isHighlighted = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = cannonVariant == CannonOriginVariant.OSC_SFC,
                transitionSpec = { OscMotion.panelCrossfade(reducedMotion) },
                label = "MatrixTitleTransition",
                modifier = Modifier.weight(1f)
            ) { isSfcTitle ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isSfcTitle) {
                            "SFC DUAL-CHANNEL TERMINAL"
                        } else {
                            "BINARY PUNCH-CARD MATRIX (5×13)"
                        },
                        style = OscTextStyles.SectionTitle,
                        color = HighlightWhite
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isSfcTitle) {
                            "PRIMARY CANNON CHANNEL SWITCHES"
                        } else {
                            "PRIMARY PUNCH-CARD RELAY CONFIGURATION"
                        },
                        style = OscTextStyles.MicroLabel,
                        fontSize = 8.5.sp,
                        color = LiveRed
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusBadge(isValid = isValid)
        }

        AnimatedContent(
            targetState = isSfcDisplay,
            transitionSpec = { OscMotion.panelCrossfadeWithSize(reducedMotion) },
            label = "MatrixBodyTransition",
            modifier = Modifier.fillMaxWidth()
        ) { sfc ->
            if (sfc && sfcTerminal != null) {
                SfcTerminalDisplay(sfcTerminal = sfcTerminal)
            } else {
                Mk6GridDisplay(binaryGrid = binaryGrid)
            }
        }
    }
}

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

/**
 * Single-Canvas GPU-friendly 5x13 LED Matrix renderer.
 * Eliminates 65 individual RenderNode shadow casters, 65 clip layers, and 65 animateFloatAsState loops.
 */
@Composable
private fun Mk6GridDisplay(binaryGrid: List<List<Int>>) {
    val reducedMotion = LocalReducedMotion.current
    val revealAnim = remember(binaryGrid) { Animatable(if (reducedMotion) 1f else 0.15f) }
    LaunchedEffect(binaryGrid, reducedMotion) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            revealAnim.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF0030305), Color(0xFA060609))
                )
            )
            .border(0.9.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        val bulbSize = ((maxWidth - 20.dp) / 17.5f).coerceIn(8.dp, 16.dp)
        val headerBarHeight = 5.dp
        val rowGap = 5.dp
        val totalRows = binaryGrid.size.coerceAtLeast(5)
        val canvasHeight: Dp = headerBarHeight * 2 + 12.dp + bulbSize * totalRows + rowGap * (totalRows - 1)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeight)
        ) {
            val w = size.width
            if (w <= 4f) return@Canvas
            val reveal = revealAnim.value.coerceIn(0f, 1f)
            val bulbPx = bulbSize.toPx()
            val bulbR = bulbPx * 0.5f
            val headerW = (bulbPx * 0.78f).coerceIn(6.dp.toPx(), 12.dp.toPx())
            val headerH = headerBarHeight.toPx()
            val rowBarW = (bulbPx * 0.65f).coerceIn(5.dp.toPx(), 10.dp.toPx())
            val gapPx = rowGap.toPx()
            val barCorner = CornerRadius(2.dp.toPx(), 2.dp.toPx())

            // 15 slots across width: [rowBar] + 13 columns + [rowBar]
            val slotCount = 15
            val stepX = (w - rowBarW) / (slotCount - 1).toFloat()

            fun colCenterX(colIdx: Int): Float = rowBarW * 0.5f + stepX * (colIdx + 1)

            // Top Header Color Bars
            drawRoundRect(MK6_ROW_COLORS[0], Offset.Zero, Size(rowBarW, rowBarW), barCorner)
            for (c in MK6_COLUMN_COLORS.indices) {
                val cx = colCenterX(c)
                drawRoundRect(
                    color = MK6_COLUMN_COLORS[c],
                    topLeft = Offset(cx - headerW * 0.5f, (rowBarW - headerH) * 0.5f),
                    size = Size(headerW, headerH),
                    cornerRadius = barCorner
                )
            }
            drawRoundRect(MK6_ROW_COLORS[0], Offset(w - rowBarW, 0f), Size(rowBarW, rowBarW), barCorner)

            var yCursor = maxOf(rowBarW, headerH) + 6.dp.toPx()

            // 5x13 Matrix Bulbs drawn in one batched Canvas pass
            binaryGrid.forEachIndexed { rowIdx, row ->
                val rowColor = MK6_ROW_COLORS.getOrElse(rowIdx) { Row1 }
                drawRoundRect(rowColor, Offset(0f, yCursor), Size(rowBarW, bulbPx), barCorner)

                row.forEachIndexed { colIdx, bit ->
                    val cx = colCenterX(colIdx)
                    val cy = yCursor + bulbR
                    drawBatchedLedBulb(
                        center = Offset(cx, cy),
                        radius = bulbR,
                        onProgress = if (bit == 1) reveal else 0f,
                        activeColor = LedRedOn,
                        inactiveColor = LedRedOff
                    )
                }

                drawRoundRect(rowColor, Offset(w - rowBarW, yCursor), Size(rowBarW, bulbPx), barCorner)
                yCursor += bulbPx + gapPx
            }

            yCursor += 6.dp.toPx() - gapPx

            // Bottom Header Color Bars
            drawRoundRect(MK6_ROW_COLORS[4], Offset(0f, yCursor), Size(rowBarW, rowBarW), barCorner)
            for (c in MK6_COLUMN_COLORS.indices) {
                val cx = colCenterX(c)
                drawRoundRect(
                    color = MK6_COLUMN_COLORS[c],
                    topLeft = Offset(cx - headerW * 0.5f, yCursor + (rowBarW - headerH) * 0.5f),
                    size = Size(headerW, headerH),
                    cornerRadius = barCorner
                )
            }
            drawRoundRect(MK6_ROW_COLORS[4], Offset(w - rowBarW, yCursor), Size(rowBarW, rowBarW), barCorner)
        }
    }
}

@Composable
private fun SfcTerminalDisplay(sfcTerminal: SfcTerminal) {
    val reducedMotion = LocalReducedMotion.current
    val revealAnim = remember(sfcTerminal) { Animatable(if (reducedMotion) 1f else 0.15f) }
    LaunchedEffect(sfcTerminal, reducedMotion) {
        if (reducedMotion) {
            revealAnim.snapTo(1f)
        } else {
            revealAnim.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF0030305), Color(0xFA060609))
                )
            )
            .border(0.9.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        val bulbSize = ((maxWidth - 16.dp) / 18.5f).coerceIn(8.dp, 16.dp)

        Column(modifier = Modifier.fillMaxWidth()) {
            // Orange Channel Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ORANGE: ${sfcTerminal.orange}",
                    style = OscTextStyles.NumericCompact,
                    fontSize = 12.sp,
                    color = LedOrangeOn
                )
                Text(
                    text = if (sfcTerminal.orange < 0) "NEG (−)" else "POS (+)",
                    style = OscTextStyles.MicroLabel,
                    color = if (sfcTerminal.orange < 0) LiveRed else HighlightWhite
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            SfcChannelBitRowCanvas(
                bits = sfcTerminal.orangeBits,
                activeColor = LedOrangeOn,
                inactiveColor = Color(0xFF1A1006),
                bulbSize = bulbSize,
                revealProgress = revealAnim
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Blue Channel Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BLUE: ${sfcTerminal.blue}",
                    style = OscTextStyles.NumericCompact,
                    fontSize = 12.sp,
                    color = LedBlueOn
                )
                Text(
                    text = if (sfcTerminal.blue < 0) "NEG (−)" else "POS (+)",
                    style = OscTextStyles.MicroLabel,
                    color = if (sfcTerminal.blue < 0) LiveRed else HighlightWhite
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            SfcChannelBitRowCanvas(
                bits = sfcTerminal.blueBits,
                activeColor = LedBlueOn,
                inactiveColor = Color(0xFF08121E),
                bulbSize = bulbSize,
                revealProgress = revealAnim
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
            .height(bulbSize)
    ) {
        val count = bits.size
        if (count == 0 || size.width <= 2f) return@Canvas
        val bulbPx = min(bulbSize.toPx(), size.height)
        val r = bulbPx * 0.5f
        val step = if (count > 1) (size.width - bulbPx) / (count - 1).toFloat() else 0f
        val cy = size.height * 0.5f
        val p = revealProgress.value.coerceIn(0f, 1f)

        bits.forEachIndexed { idx, bit ->
            val cx = r + step * idx
            drawBatchedLedBulb(
                center = Offset(cx, cy),
                radius = r,
                onProgress = if (bit == 1) p else 0f,
                activeColor = activeColor,
                inactiveColor = inactiveColor
            )
        }
    }
}

private fun DrawScope.drawBatchedLedBulb(
    center: Offset,
    radius: Float,
    onProgress: Float,
    activeColor: Color,
    inactiveColor: Color
) {
    if (radius <= 0.5f) return

    if (onProgress > 0.02f) {
        // Soft luminous outer halo (replaces expensive RenderNode shadow layers!)
        drawCircle(
            color = activeColor.copy(alpha = 0.28f * onProgress),
            radius = radius * 1.48f,
            center = center
        )
        drawCircle(
            color = lerp(AmoledBlack, activeColor, onProgress),
            radius = radius,
            center = center
        )
        drawCircle(
            color = lerp(inactiveColor, HighlightWhite, onProgress * 0.85f),
            radius = radius * 0.56f,
            center = center
        )
        drawCircle(
            color = HighlightWhite.copy(alpha = 0.90f * onProgress),
            radius = (radius * 0.22f).coerceAtLeast(1f),
            center = Offset(center.x - radius * 0.26f, center.y - radius * 0.26f)
        )
    } else {
        drawCircle(
            color = inactiveColor,
            radius = radius,
            center = center
        )
    }

    drawCircle(
        color = lerp(Color(0x26FFFFFF), HighlightWhite.copy(alpha = 0.80f), onProgress),
        radius = (radius - 0.45.dp.toPx()).coerceAtLeast(0.5f),
        center = center,
        style = Stroke(width = 0.9.dp.toPx())
    )
}
