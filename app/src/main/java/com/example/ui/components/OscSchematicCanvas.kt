package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CalculationResult
import com.example.domain.Coordinates
import com.example.ui.audio.SoundEngine
import com.example.ui.theme.*
import kotlin.math.*

@Composable
fun OscSchematicCanvas(
    origin: Coordinates,
    target: Coordinates,
    result: CalculationResult,
    modifier: Modifier = Modifier
) {
    val metrics = LocalPopupMetrics.current
    val reducedMotion = LocalReducedMotion.current

    // Keep State<Float> reference and read ONLY inside drawWithCache -> zero 60fps recompositions!
    val pulseAlphaState: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(0.85f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "OpticalRadar")
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "TargetPulseAlpha"
        )
    }

    val dx = target.x - origin.x
    val dz = target.z - origin.z
    val distance = sqrt(dx * dx + dz * dz)
    val rawUnitX = if (distance > 0.0001) (dx / distance).toFloat() else 0f
    val rawUnitZ = if (distance > 0.0001) (dz / distance).toFloat() else 0f
    val rawReach = if (distance > 0.0001) 0.78f else 0f
    val rawAzimuth = result.azimuthDegrees.toFloat()

    val vectorSpec: FiniteAnimationSpec<Float> = if (reducedMotion) {
        tween(90)
    } else {
        spring(dampingRatio = 0.80f, stiffness = 320f)
    }
    val unitXState = animateFloatAsState(rawUnitX, vectorSpec, label = "RadarUnitX")
    val unitZState = animateFloatAsState(rawUnitZ, vectorSpec, label = "RadarUnitZ")
    val reachState = animateFloatAsState(rawReach, vectorSpec, label = "RadarReach")
    val azimuthState = animateFloatAsState(rawAzimuth, vectorSpec, label = "RadarAzimuth")

    val sweepProgress = remember(result) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(result, reducedMotion) {
        if (reducedMotion) {
            sweepProgress.snapTo(1f)
        } else {
            sweepProgress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 280f))
        }
    }

    var lastPingedAzimuth by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(result.azimuthDegrees) {
        val prev = lastPingedAzimuth
        if (prev == null || abs(prev - result.azimuthDegrees) > 0.5) {
            lastPingedAzimuth = result.azimuthDegrees
            SoundEngine.instance.playRadarPing()
        }
    }

    val canvasHeight = when {
        metrics.isVeryCompactHeight -> 156.dp
        metrics.isCompactHeight -> 192.dp
        else -> 244.dp
    }

    val ringDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 7f)) }

    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("radar_alignment_panel"),
        shape = RoundedCornerShape(24.dp),
        cornerRadius = 24.dp,
        isHighlighted = false,
        accentRimColor = Crimson,
        contentPadding = PaddingValues(if (metrics.isCompactWidth) 10.dp else 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Intentional Section Header integrating the repositioned Alignment Radar cleanly
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AZIMUTH & TRAJECTORY RADAR",
                        style = OscTextStyles.SectionTitle,
                        color = HighlightWhite
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "BEARING VECTOR VERIFICATION",
                        style = OscTextStyles.MicroLabel,
                        fontSize = 8.5.sp,
                        color = LiveRed
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0x28FF1744))
                        .border(0.8.dp, LiveRed.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${"%.1f".format(result.azimuthDegrees)}°",
                        style = OscTextStyles.NumericCompact,
                        fontSize = 11.sp,
                        color = HighlightWhite
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(canvasHeight)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF100306),
                                Color(0xFF040406),
                                AmoledBlack
                            )
                        )
                    )
                    .border(0.8.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp))
            ) {
                // Static bezel geometry, trig tables & brushes cached cleanly inside drawWithCache
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (metrics.isCompactWidth) 12.dp else 18.dp)
                        .drawWithCache {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = min(size.width, size.height) / 2f * 0.86f
                            if (radius <= 2f) {
                                return@drawWithCache onDrawBehind {}
                            }

                            val centerGlowBrush = Brush.radialGradient(
                                colors = listOf(DeepRed.copy(alpha = 0.36f), Color.Transparent),
                                center = center,
                                radius = radius
                            )
                            val wedgeBrush = Brush.radialGradient(
                                colors = listOf(
                                    LiveRed.copy(alpha = 0.28f),
                                    Crimson.copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = radius
                            )
                            val ringRadii = floatArrayOf(radius * 0.25f, radius * 0.50f, radius * 0.75f, radius)
                            val tickStarts = Array(24) { Offset.Zero }
                            val tickEnds = Array(24) { Offset.Zero }
                            val tickCardinal = BooleanArray(24)
                            for (idx in 0 until 24) {
                                val deg = idx * 15
                                val rad = Math.toRadians(deg.toDouble())
                                val isCard = deg % 90 == 0
                                val innerR = radius * if (isCard) 0.90f else 0.95f
                                val c = cos(rad).toFloat()
                                val s = sin(rad).toFloat()
                                tickStarts[idx] = Offset(center.x + c * innerR, center.y + s * innerR)
                                tickEnds[idx] = Offset(center.x + c * radius, center.y + s * radius)
                                tickCardinal[idx] = isCard
                            }

                            val outerRingColor = HighlightWhite.copy(alpha = 0.24f)
                            val innerRingColor = SecondaryText.copy(alpha = 0.16f)
                            val cardinalTickColor = HighlightWhite.copy(alpha = 0.45f)
                            val minorTickColor = SecondaryText.copy(alpha = 0.22f)
                            val outerStroke = Stroke(width = 1.dp.toPx())
                            val dashedStroke = Stroke(width = 0.75.dp.toPx(), pathEffect = ringDashEffect)
                            val cardinalStroke = 1.3.dp.toPx()
                            val minorStroke = 0.8.dp.toPx()
                            val trajectoryWidth = 2.2.dp.toPx()
                            val originOuterStroke = Stroke(width = 1.dp.toPx())
                            val originOuterR = 7.dp.toPx()
                            val originInnerR = 3.dp.toPx()
                            val trajectoryUnitBrush = Brush.horizontalGradient(
                                colors = listOf(HighlightWhite, LiveRed),
                                startX = 0f,
                                endX = 1f
                            )

                            onDrawBehind {
                                drawCircle(brush = centerGlowBrush, radius = radius, center = center)

                                for (idx in ringRadii.indices) {
                                    val isOuter = idx == ringRadii.lastIndex
                                    drawCircle(
                                        color = if (isOuter) outerRingColor else innerRingColor,
                                        radius = ringRadii[idx],
                                        center = center,
                                        style = if (isOuter) outerStroke else dashedStroke
                                    )
                                }

                                for (idx in 0 until 24) {
                                    drawLine(
                                        color = if (tickCardinal[idx]) cardinalTickColor else minorTickColor,
                                        start = tickStarts[idx],
                                        end = tickEnds[idx],
                                        strokeWidth = if (tickCardinal[idx]) cardinalStroke else minorStroke
                                    )
                                }

                                drawLine(
                                    color = innerRingColor,
                                    start = Offset(center.x - radius, center.y),
                                    end = Offset(center.x + radius, center.y),
                                    strokeWidth = minorStroke
                                )
                                drawLine(
                                    color = innerRingColor,
                                    start = Offset(center.x, center.y - radius),
                                    end = Offset(center.x, center.y + radius),
                                    strokeWidth = minorStroke
                                )

                                val sweep = sweepProgress.value
                                val animUnitX = unitXState.value
                                val animUnitZ = unitZState.value
                                val animReach = reachState.value
                                val animAzimuth = azimuthState.value

                                val targetOffset = Offset(
                                    center.x + animUnitX * radius * animReach * sweep,
                                    center.y + animUnitZ * radius * animReach * sweep
                                )

                                drawArc(
                                    brush = wedgeBrush,
                                    startAngle = -90f,
                                    sweepAngle = animAzimuth,
                                    useCenter = true,
                                    topLeft = Offset(center.x - radius, center.y - radius),
                                    size = Size(radius * 2f, radius * 2f)
                                )

                                val targetCenterDotR = 2.8.dp.toPx()
                                val lineLen = (targetOffset - center).getDistance()
                                if (lineLen > 1f) {
                                    val angleDeg = Math.toDegrees(
                                        atan2(
                                            (targetOffset.y - center.y).toDouble(),
                                            (targetOffset.x - center.x).toDouble()
                                        )
                                    ).toFloat()
                                    withTransform({
                                        translate(left = center.x, top = center.y)
                                        rotate(degrees = angleDeg, pivot = Offset.Zero)
                                        scale(scaleX = lineLen, scaleY = 1f, pivot = Offset.Zero)
                                    }) {
                                        drawLine(
                                            brush = trajectoryUnitBrush,
                                            start = Offset.Zero,
                                            end = Offset(1f, 0f),
                                            strokeWidth = trajectoryWidth,
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }

                                drawCircle(
                                    color = HighlightWhite.copy(alpha = 0.35f),
                                    radius = originOuterR,
                                    center = center,
                                    style = originOuterStroke
                                )
                                drawCircle(
                                    color = HighlightWhite,
                                    radius = originInnerR,
                                    center = center
                                )
                                drawCircle(
                                    color = HighlightWhite,
                                    radius = targetCenterDotR,
                                    center = targetOffset
                                )
                            }
                        }
                )

                // GPU-layer-isolated 60fps reticle pulse: RenderNode alpha updates without invalidating any drawWithCache block
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (metrics.isCompactWidth) 12.dp else 18.dp)
                        .graphicsLayer {
                            alpha = pulseAlphaState.value.coerceIn(0f, 1f)
                        }
                        .drawWithCache {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = min(size.width, size.height) / 2f * 0.86f
                            if (radius <= 2f) {
                                return@drawWithCache onDrawBehind {}
                            }
                            val haloPulseR = 12.dp.toPx()
                            val ringReticleR = 6.5.dp.toPx()
                            val reticleStroke = Stroke(width = 1.6.dp.toPx())
                            val haloColor = LiveRed.copy(alpha = 0.25f)

                            onDrawBehind {
                                val sweep = sweepProgress.value
                                val targetOffset = Offset(
                                    center.x + unitXState.value * radius * reachState.value * sweep,
                                    center.y + unitZState.value * radius * reachState.value * sweep
                                )
                                drawCircle(
                                    color = haloColor,
                                    radius = haloPulseR,
                                    center = targetOffset
                                )
                                drawCircle(
                                    color = LiveRed,
                                    radius = ringReticleR,
                                    center = targetOffset,
                                    style = reticleStroke
                                )
                            }
                        }
                )

                // Cardinal Labels
                Text(
                    text = "N · 0°",
                    style = OscTextStyles.MicroLabel,
                    fontSize = 9.sp,
                    color = HighlightWhite.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                )
                Text(
                    text = "S · 180°",
                    style = OscTextStyles.MicroLabel,
                    fontSize = 9.sp,
                    color = SecondaryText.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp)
                )
                Text(
                    text = "E +X",
                    style = OscTextStyles.MicroLabel,
                    fontSize = 9.sp,
                    color = SecondaryText.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "W −X",
                    style = OscTextStyles.MicroLabel,
                    fontSize = 9.sp,
                    color = SecondaryText.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp)
                )

                // Frosted Glass HUD Telemetry Pill (Top Left)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(if (metrics.isCompactWidth) 6.dp else 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xB3070709))
                        .border(0.8.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "AZM ${"%.1f".format(result.azimuthDegrees)}°",
                        style = OscTextStyles.NumericCompact,
                        fontSize = if (metrics.isCompactWidth) 10.sp else 11.sp,
                        color = LiveRed
                    )
                    Text(
                        text = "DST ${"%,.0f".format(result.distance)}m",
                        style = OscTextStyles.NumericCompact,
                        fontSize = if (metrics.isCompactWidth) 9.sp else 10.sp,
                        color = HighlightWhite
                    )
                }

                // Frosted Glass HUD Delta Pill (Bottom Right)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (metrics.isCompactWidth) 6.dp else 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xB3070709))
                        .border(0.8.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "ΔX %+.0f".format(target.x - origin.x),
                        style = OscTextStyles.NumericCompact,
                        fontSize = if (metrics.isCompactWidth) 9.sp else 10.sp,
                        color = SecondaryText
                    )
                    Text(
                        text = "ΔZ %+.0f".format(target.z - origin.z),
                        style = OscTextStyles.NumericCompact,
                        fontSize = if (metrics.isCompactWidth) 9.sp else 10.sp,
                        color = SecondaryText
                    )
                    Text(
                        text = "ΔY %+.0f".format(target.y - origin.y),
                        style = OscTextStyles.NumericCompact,
                        fontSize = if (metrics.isCompactWidth) 9.sp else 10.sp,
                        color = HighlightWhite
                    )
                }
            }
        }
    }
}
