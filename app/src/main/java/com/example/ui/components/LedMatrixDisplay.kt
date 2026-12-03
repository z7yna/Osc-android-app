package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CannonOriginVariant
import com.example.domain.SfcTerminal
import com.example.ui.theme.*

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
            .oscAnimateContentSize(reducedMotion),
        borderColor = if (isValid) Crimson else LiveRed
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
                Text(
                    text = if (isSfcTitle) {
                        "SFC DUAL-CHANNEL TERMINAL"
                    } else {
                        "BINARY PUNCH-CARD MATRIX (5×13)"
                    },
                    style = OscTextStyles.SectionTitle,
                    color = HighlightWhite
                )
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

@Composable
private fun Mk6GridDisplay(binaryGrid: List<List<Int>>) {
    val columnColors = listOf(
        ColBlueDark, ColBlueDark, ColBlueDark,
        ColBlueLight,
        ColGreen, ColGreen,
        ColYellow,
        ColOrange, ColOrange, ColOrange,
        ColRed,
        ColBrown, ColBrown
    )

    val rowColors = listOf(Row1, Row2, Row3, Row4, Row5)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF0030305), Color(0xFA060609))
                )
            )
            .border(0.9.dp, Color(0x24FFFFFF), RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        // Fit 13 bulbs + 2 row bars + gaps safely within narrow floating windows
        val bulbSize = ((maxWidth - 20.dp) / 17.5f).coerceIn(8.dp, 16.dp)
        val headerBarWidth = (bulbSize * 0.78f).coerceIn(6.dp, 12.dp)
        val rowBarWidth = (bulbSize * 0.65f).coerceIn(5.dp, 10.dp)

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header Colors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(rowBarWidth).background(rowColors[0], RoundedCornerShape(2.dp)))
                columnColors.forEach { colColor ->
                    Box(modifier = Modifier.size(headerBarWidth, 5.dp).background(colColor, RoundedCornerShape(2.dp)))
                }
                Box(modifier = Modifier.size(rowBarWidth).background(rowColors[0], RoundedCornerShape(2.dp)))
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Matrix Rows
            binaryGrid.forEachIndexed { rowIdx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(rowBarWidth, bulbSize)
                            .background(rowColors.getOrElse(rowIdx) { Row1 }, RoundedCornerShape(2.dp))
                    )

                    row.forEach { value ->
                        LedBulb(
                            isOn = value == 1,
                            activeColor = LedRedOn,
                            inactiveColor = LedRedOff,
                            bulbSize = bulbSize
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(rowBarWidth, bulbSize)
                            .background(rowColors.getOrElse(rowIdx) { Row1 }, RoundedCornerShape(2.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Bottom Header Colors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(rowBarWidth).background(rowColors[4], RoundedCornerShape(2.dp)))
                columnColors.forEach { colColor ->
                    Box(modifier = Modifier.size(headerBarWidth, 5.dp).background(colColor, RoundedCornerShape(2.dp)))
                }
                Box(modifier = Modifier.size(rowBarWidth).background(rowColors[4], RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
private fun SfcTerminalDisplay(sfcTerminal: SfcTerminal) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF0030305), Color(0xFA060609))
                )
            )
            .border(0.9.dp, Color(0x24FFFFFF), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        val bulbSize = ((maxWidth - 16.dp) / 18.5f).coerceIn(8.dp, 16.dp)

        Column(modifier = Modifier.fillMaxWidth()) {
            // Orange Channel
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                sfcTerminal.orangeBits.forEach { bit ->
                    LedBulb(
                        isOn = bit == 1,
                        activeColor = LedOrangeOn,
                        inactiveColor = Color(0xFF1A1006),
                        bulbSize = bulbSize
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Blue Channel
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                sfcTerminal.blueBits.forEach { bit ->
                    LedBulb(
                        isOn = bit == 1,
                        activeColor = LedBlueOn,
                        inactiveColor = Color(0xFF08121E),
                        bulbSize = bulbSize
                    )
                }
            }
        }
    }
}

@Composable
private fun LedBulb(
    isOn: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    bulbSize: Dp = 16.dp
) {
    val reducedMotion = LocalReducedMotion.current
    val onProgressRaw by animateFloatAsState(
        targetValue = if (isOn) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(80)
        } else {
            androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 420f)
        },
        label = "LedBulbIllumination"
    )
    val onProgress = onProgressRaw.coerceIn(0f, 1f)
    val coreColor = lerp(inactiveColor, HighlightWhite, onProgress)
    val midColor = lerp(AmoledBlack, activeColor, onProgress)
    val edgeColor = lerp(AmoledBlack, activeColor.copy(alpha = 0.85f), onProgress)
    val rimColor = lerp(Color(0x26FFFFFF), HighlightWhite.copy(alpha = 0.82f), onProgress)

    Box(
        modifier = Modifier
            .size(bulbSize)
            .shadow(
                elevation = (8f * onProgress).dp,
                shape = CircleShape,
                spotColor = activeColor.copy(alpha = onProgress),
                ambientColor = activeColor.copy(alpha = onProgress)
            )
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(coreColor, midColor, edgeColor)
                )
            )
            .border(
                width = 0.9.dp,
                color = rimColor,
                shape = CircleShape
            )
            .drawBehind {
                if (onProgress > 0.02f) {
                    val specularRadius = (size.minDimension * (0.10f + 0.06f * onProgress)).coerceAtLeast(1f)
                    drawCircle(
                        color = HighlightWhite.copy(alpha = 0.9f * onProgress),
                        radius = specularRadius,
                        center = androidx.compose.ui.geometry.Offset(
                            x = size.width * 0.34f,
                            y = size.height * 0.34f
                        )
                    )
                }
            }
    )
}
