package com.example.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.haptics.VisualHapticState
import com.example.ui.haptics.liquidGlassClickable
import com.example.ui.haptics.liquidGlassJumpTransform
import com.example.ui.haptics.rememberVisualHapticState
import com.example.ui.theme.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ---------------------------------------------------------------------------
// Shared Prism Backdrop State (Zero-Recomposition Coordinate & Phase Sharing)
// ---------------------------------------------------------------------------

@Stable
class PrismBackdropState {
    var rootWidthPx: Float = 0f
    var rootHeightPx: Float = 0f
    private val inputScrollState = mutableFloatStateOf(0f)
    private val resultsScrollState = mutableFloatStateOf(0f)
    private val historyScrollState = mutableFloatStateOf(0f)
    internal var scrollParallaxState: State<Float>? = null
    internal var rootsPhaseState: State<Float>? = null

    fun updateScrollProgress(screenOrdinal: Int, progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        when (screenOrdinal) {
            0 -> inputScrollState.floatValue = clamped
            1 -> resultsScrollState.floatValue = clamped
            else -> historyScrollState.floatValue = clamped
        }
    }

    fun targetParallaxForScreen(screenOrdinal: Int): Float = when (screenOrdinal) {
        0 -> inputScrollState.floatValue
        1 -> resultsScrollState.floatValue + 0.35f
        else -> historyScrollState.floatValue + 0.2f
    }

    val currentParallax: Float
        get() = scrollParallaxState?.value ?: 0f

    val currentRootsPhase: Float
        get() = rootsPhaseState?.value ?: 0f
}

val LocalPrismBackdropState = compositionLocalOf<PrismBackdropState?> { null }

private class GlassBoundsRef {
    var leftPx: Float = 0f
    var topPx: Float = 0f
    var widthPx: Float = 0f
    var heightPx: Float = 0f
}

// ---------------------------------------------------------------------------
// Shared AGSL Field + Prism Warp Optical Refraction Shaders (API 33+)
// ---------------------------------------------------------------------------

private const val AGSL_ROOTS_FIELD_HELPERS = """
    float evalFilament(
        float2 p,
        float2 orig,
        float dirX,
        float dirY,
        float segLen,
        float amp,
        float freq,
        float speed,
        float phase,
        float time
    ) {
        float2 d = p - orig;
        float u = d.x * dirX + d.y * dirY;
        if (u <= 0.0 || u >= segLen) return 0.0;
        float v = -d.x * dirY + d.y * dirX;
        if (abs(v) > 0.14) return 0.0;

        float t = clamp(u / max(segLen, 0.001), 0.0, 1.0);
        float wave = amp * (0.24 + 0.90 * t) * sin(t * freq * 3.14159 - time * speed + phase);
        float dist = abs(v - wave);
        float endFade = smoothstep(0.0, 0.08, t) * (1.0 - smoothstep(0.58, 1.0, t));
        float core = exp(-dist * 155.0) * endFade;
        float halo = exp(-dist * 34.0) * endFade * 0.34;
        float forkU = u - segLen * 0.42;
        float forkGlow = 0.0;
        if (forkU > 0.0 && forkU < segLen * 0.44) {
            float forkV = (v - wave * 0.45) - forkU * 0.48;
            float forkDist = abs(forkV);
            if (forkDist < 0.14) {
                forkGlow = (exp(-forkDist * 190.0) + exp(-forkDist * 40.0) * 0.28) * endFade * 0.72;
            }
        }
        return core + halo + forkGlow;
    }

    float3 sampleRootsAtmosphere(float2 worldFrag, float2 rootRes, float parallaxPx, float time) {
        float2 safeRes = max(rootRes, float2(1.0));
        float minDim = min(safeRes.x, safeRes.y);
        float invMin = 1.0 / max(minDim, 1.0);
        float2 p = float2(worldFrag.x, worldFrag.y + parallaxPx) * invMin;
        float2 aspectScale = safeRes * invMin;

        float field = 0.0;
        field += evalFilament(p, float2(-0.04, 0.07) * aspectScale, 0.75, 0.66, 0.68, 0.048, 2.5, 0.55, 0.2, time) * 0.88;
        field += evalFilament(p, float2(0.48, -0.03) * aspectScale, 0.08, 0.996, 0.52, 0.038, 2.8, 0.50, 2.7, time) * 0.74;
        field += evalFilament(p, float2(1.04, 0.16) * aspectScale, -0.78, 0.62, 0.64, 0.044, 2.9, 0.48, 1.7, time) * 0.82;
        field += evalFilament(p, float2(-0.04, 0.52) * aspectScale, 0.96, 0.27, 0.62, 0.042, 3.0, 0.62, 3.4, time) * 0.76;
        field += evalFilament(p, float2(1.03, 0.58) * aspectScale, -0.88, 0.47, 0.64, 0.046, 2.7, 0.50, 4.8, time) * 0.80;
        field += evalFilament(p, float2(0.18, 1.04) * aspectScale, 0.38, -0.92, 0.62, 0.044, 2.8, 0.58, 2.2, time) * 0.84;
        field += evalFilament(p, float2(0.84, 1.04) * aspectScale, -0.40, -0.91, 0.60, 0.042, 3.0, 0.52, 5.5, time) * 0.78;

        float3 liveRed = float3(1.0, 0.09, 0.267);
        float3 crimson = float3(0.69, 0.0, 0.125);
        float intensity = clamp(field, 0.0, 1.35);
        return mix(crimson * intensity * 0.95, liveRed * intensity, smoothstep(0.18, 0.85, intensity));
    }
"""

private const val RED_ROOTS_ATMOSPHERE_SHADER_SRC = """
    uniform float2 uResolution;
    uniform float uParallaxY;
    uniform float uTime;
""" + AGSL_ROOTS_FIELD_HELPERS + """
    half4 main(float2 fragCoord) {
        float3 roots = sampleRootsAtmosphere(fragCoord, uResolution, uParallaxY, uTime);
        return half4(roots, 1.0);
    }
"""

private const val PRISM_WARP_GLASS_SHADER_SRC = """
    uniform float2 uResolution;
    uniform float2 uOffsetInRoot;
    uniform float2 uRootRes;
    uniform float uCornerRadius;
    uniform float uRimWidth;
    uniform float uParallaxY;
    uniform float uTime;
    uniform float2 uTouch;
    uniform float uTouchGlow;
    uniform float uHighlight;
    uniform float uPressJump;
""" + AGSL_ROOTS_FIELD_HELPERS + """
    half4 main(float2 fragCoord) {
        float2 size = max(uResolution, float2(4.0));
        float2 halfSize = size * 0.5;
        float maxCorner = max(min(halfSize.x, halfSize.y) - 0.5, 1.01);
        float cornerR = clamp(uCornerRadius, 1.0, maxCorner);
        float2 localP = fragCoord - halfSize;

        // Exact rounded-box SDF and analytic outward lens bevel normal
        float2 q = abs(localP) - (halfSize - float2(cornerR));
        float sdf = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cornerR;

        float2 sgn = float2(localP.x >= 0.0 ? 1.0 : -1.0, localP.y >= 0.0 ? 1.0 : -1.0);
        float2 n = float2(0.0, sgn.y);
        if (q.x > 0.0 && q.y > 0.0) {
            n = normalize(max(q, float2(0.0001))) * sgn;
        } else if (q.x > q.y) {
            n = float2(sgn.x, 0.0);
        }

        float rimDist = max(-sdf, 0.0);
        float rimBand = max(uRimWidth, 8.0);
        float bevelT = 1.0 - smoothstep(0.0, rimBand, rimDist);
        // Thick glass lens profile concentrated at outer edge & curved corners
        float bevelCurve = bevelT * bevelT * (0.35 + 0.65 * bevelT);
        float sin2 = 2.0 * n.x * n.y;
        float cos2 = n.x * n.x - n.y * n.y;
        float cornerLensBoost = smoothstep(0.18, 0.92, abs(sin2));
        float warpWeight = bevelCurve * (1.0 + 0.95 * cornerLensBoost) * (1.0 + 0.50 * uPressJump);

        float2 worldBase = fragCoord + uOffsetInRoot;
        float2 rootRes = max(uRootRes, size);

        // Single-pass curved lens refraction + chromatic spectral dispersion at bezel/corners;
        // translucent obsidian center lets real AmoledRedAtmosphereBackground shine through at zero cost
        float3 refractedBg = float3(0.0);
        if (warpWeight > 0.035) {
            float2 tang = float2(-n.y, n.x) * cornerLensBoost * bevelCurve * 6.5;
            float2 refractOffset = -n * (warpWeight * rimBand * 1.45) + tang;
            float3 s = sampleRootsAtmosphere(worldBase + refractOffset, rootRes, uParallaxY, uTime);
            float3 dispersed = s * float3(1.16, 0.94, 0.85) + float3(0.0, s.b * 0.18, s.r * 0.24) * cornerLensBoost;
            refractedBg = mix(s, dispersed, warpWeight) * (0.48 + 0.62 * warpWeight);
        }

        // Fast polynomial bezel falloffs & shape-responsive prism dispersion iridescence
        float bevelFalloff = max(1.0 - rimDist * 0.14, 0.0);
        float bevelSharp = bevelFalloff * bevelFalloff * bevelFalloff;
        float causticBand = max(1.0 - abs(rimDist - rimBand * 0.34) * 0.18, 0.0);
        float innerCaustic = (causticBand * causticBand) * (0.45 + 0.55 * cornerLensBoost);
        float phi = 0.8 + uPressJump * 1.4;
        float prismWave = 0.5 + 0.5 * (sin2 * cos(phi) + cos2 * sin(phi));

        float3 white = float3(1.0, 1.0, 1.0);
        float3 lightRed = float3(1.0, 0.36, 0.49);
        float3 liveRed = float3(1.0, 0.09, 0.267);
        float3 crimson = float3(0.69, 0.0, 0.125);
        float3 iceCyan = float3(0.49, 0.83, 0.99);

        float3 dispersionTint = mix(iceCyan * 0.72, liveRed, prismWave * 0.72 + 0.18 * uHighlight);
        float3 rimColor = mix(white * 0.86, mix(crimson, liveRed, 0.45 + 0.55 * uHighlight), prismWave * 0.68);

        // Specular touch & jump highlight response (cohesive soft light-red tint instead of harsh white flash)
        float2 uv = fragCoord / size;
        float2 touchNorm = uTouch / size;
        float aspect = size.x / max(size.y, 1.0);
        float2 delta = float2((uv.x - touchNorm.x) * aspect, uv.y - touchNorm.y);
        float distTouchSq = dot(delta, delta);
        float touchFalloff = max(1.0 - distTouchSq * (1.75 - 0.55 * uTouchGlow), 0.0);
        float touchSpec = touchFalloff * touchFalloff * touchFalloff;

        float topSpec = (1.0 - smoothstep(0.0, 0.36, uv.y)) * (0.040 + 0.035 * uPressJump);
        float3 col = float3(0.008, 0.008, 0.012);
        col += refractedBg;
        col += white * topSpec;

        float touchAlpha = (0.07 + 0.20 * uTouchGlow + 0.09 * uPressJump) * touchSpec;
        col += mix(lightRed, liveRed, 0.28 + 0.32 * uHighlight) * touchAlpha;

        // Prism edge refraction caustic + chromatic corner dispersion
        float prismCausticStrength = (0.065 + 0.11 * cornerLensBoost + 0.10 * uPressJump) * innerCaustic;
        col += dispersionTint * prismCausticStrength;

        float edgeHighlight = bevelSharp * (0.13 + 0.12 * uHighlight + 0.14 * uTouchGlow * touchSpec + 0.11 * uPressJump);
        col += rimColor * edgeHighlight;

        float outAlpha = clamp(
            0.66 + 0.14 * bevelCurve + 0.14 * edgeHighlight + 0.08 * touchAlpha,
            0.66,
            0.92
        );
        return half4(col * outAlpha, outAlpha);
    }
"""

// ---------------------------------------------------------------------------
// 1. Pure AMOLED Black (#000000) Background with GPU Red Atmospheric Roots
// ---------------------------------------------------------------------------

private data class RootBranchSpec(
    val startNorm: Offset,
    val dirAngleRad: Float,
    val lengthNorm: Float,
    val amplitudeDp: Float,
    val waveFreq: Float,
    val speed: Float,
    val phase: Float,
    val baseStrokeDp: Float,
    val baseAlpha: Float,
    val subBranches: List<SubRootSpec>
)

private data class SubRootSpec(
    val attachT: Float,
    val forkAngleOffsetRad: Float,
    val lengthFraction: Float,
    val phaseOffset: Float
)

@Composable
fun AmoledRedAtmosphereBackground(
    scrollProgress: Float = 0f,
    @Suppress("UNUSED_PARAMETER") centerpieceGlowYFraction: Float = 0.15f,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val backdropState = LocalPrismBackdropState.current

    // Single infinite phase at root; read ONLY inside DrawScope (zero recompositions per frame!)
    val animTimeState: State<Float> = if (backdropState?.rootsPhaseState != null) {
        backdropState.rootsPhaseState!!
    } else if (reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "LiveRedRoots")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat() * 12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 56000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "RootsTime"
        )
    }

    val atmosphereShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(RED_ROOTS_ATMOSPHERE_SHADER_SRC)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val atmosphereBrush = remember(atmosphereShader) {
        atmosphereShader?.let { ShaderBrush(it) }
    }

    // Pre-allocated fallback geometry buffers for API < 33 / software renderers (zero per-frame allocations)
    val fallbackRoots = remember {
        listOf(
            RootBranchSpec(
                startNorm = Offset(-0.04f, 0.06f), dirAngleRad = 0.72f, lengthNorm = 0.64f,
                amplitudeDp = 18f, waveFreq = 2.6f, speed = 0.55f, phase = 0.2f,
                baseStrokeDp = 1.9f, baseAlpha = 0.76f,
                subBranches = listOf(SubRootSpec(0.30f, -0.48f, 0.45f, 1.1f), SubRootSpec(0.58f, 0.44f, 0.40f, 2.4f))
            ),
            RootBranchSpec(
                startNorm = Offset(0.46f, -0.04f), dirAngleRad = 1.48f, lengthNorm = 0.46f,
                amplitudeDp = 14f, waveFreq = 2.8f, speed = 0.50f, phase = 2.8f,
                baseStrokeDp = 1.55f, baseAlpha = 0.64f,
                subBranches = listOf(SubRootSpec(0.35f, -0.52f, 0.44f, 0.6f))
            ),
            RootBranchSpec(
                startNorm = Offset(1.04f, 0.14f), dirAngleRad = 2.48f, lengthNorm = 0.60f,
                amplitudeDp = 16f, waveFreq = 2.9f, speed = 0.48f, phase = 1.7f,
                baseStrokeDp = 1.75f, baseAlpha = 0.72f,
                subBranches = listOf(SubRootSpec(0.28f, 0.46f, 0.44f, 0.8f), SubRootSpec(0.62f, -0.42f, 0.38f, 2.9f))
            ),
            RootBranchSpec(
                startNorm = Offset(-0.04f, 0.50f), dirAngleRad = 0.26f, lengthNorm = 0.58f,
                amplitudeDp = 15f, waveFreq = 3.1f, speed = 0.62f, phase = 3.4f,
                baseStrokeDp = 1.65f, baseAlpha = 0.66f,
                subBranches = listOf(SubRootSpec(0.35f, 0.52f, 0.44f, 1.5f))
            ),
            RootBranchSpec(
                startNorm = Offset(1.03f, 0.58f), dirAngleRad = 2.66f, lengthNorm = 0.62f,
                amplitudeDp = 17f, waveFreq = 2.7f, speed = 0.50f, phase = 4.8f,
                baseStrokeDp = 1.8f, baseAlpha = 0.70f,
                subBranches = listOf(SubRootSpec(0.32f, -0.50f, 0.45f, 2.0f))
            ),
            RootBranchSpec(
                startNorm = Offset(0.14f, 1.04f), dirAngleRad = -1.18f, lengthNorm = 0.58f,
                amplitudeDp = 16f, waveFreq = 2.8f, speed = 0.58f, phase = 2.2f,
                baseStrokeDp = 1.85f, baseAlpha = 0.74f,
                subBranches = listOf(SubRootSpec(0.34f, 0.45f, 0.42f, 3.3f))
            ),
            RootBranchSpec(
                startNorm = Offset(0.84f, 1.04f), dirAngleRad = -1.96f, lengthNorm = 0.56f,
                amplitudeDp = 15f, waveFreq = 3.0f, speed = 0.52f, phase = 5.5f,
                baseStrokeDp = 1.75f, baseAlpha = 0.70f,
                subBranches = listOf(SubRootSpec(0.30f, -0.44f, 0.44f, 0.9f))
            )
        )
    }
    val trunkBuffer = remember { Array(19) { Offset.Zero } }
    val subBuffer = remember { Array(11) { Offset.Zero } }
    val reusablePath = remember { Path() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .drawBehind {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@drawBehind
                val parallaxScalar = backdropState?.currentParallax ?: scrollProgress
                val parallaxY = (parallaxScalar.coerceIn(0f, 1.5f) - 0.5f) * h * 0.08f
                val animTime = animTimeState.value

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    atmosphereShader != null &&
                    atmosphereBrush != null
                ) {
                    try {
                        atmosphereShader.setFloatUniform("uResolution", w, h)
                        atmosphereShader.setFloatUniform("uParallaxY", parallaxY)
                        atmosphereShader.setFloatUniform("uTime", animTime)
                        drawRect(brush = atmosphereBrush)
                        return@drawBehind
                    } catch (_: Throwable) {
                        // Fall through cleanly if software canvas lacks RuntimeShader support
                    }
                }

                val diag = min(w, h) * 1.15f
                if (diag <= 1f) return@drawBehind
                fallbackRoots.forEach { root ->
                    drawFallbackRedRoot(
                        root = root,
                        canvasW = w,
                        canvasH = h,
                        scaleLength = diag,
                        parallaxY = parallaxY,
                        animTime = animTime,
                        trunkBuffer = trunkBuffer,
                        subBuffer = subBuffer,
                        path = reusablePath
                    )
                }
            }
    )
}

private fun DrawScope.drawFallbackRedRoot(
    root: RootBranchSpec,
    canvasW: Float,
    canvasH: Float,
    scaleLength: Float,
    parallaxY: Float,
    animTime: Float,
    trunkBuffer: Array<Offset>,
    subBuffer: Array<Offset>,
    path: Path
) {
    val start = Offset(root.startNorm.x * canvasW, root.startNorm.y * canvasH - parallaxY)
    val totalLen = root.lengthNorm * scaleLength
    if (totalLen <= 2f) return
    val cosA = cos(root.dirAngleRad)
    val sinA = sin(root.dirAngleRad)
    val perpX = -sinA
    val perpY = cosA
    val ampPx = root.amplitudeDp.dp.toPx()

    val steps = trunkBuffer.size - 1
    for (i in 0..steps) {
        val t = i.toFloat() / steps.toFloat()
        val dist = totalLen * t
        val wave = sin(t * root.waveFreq * PI.toFloat() - animTime * root.speed + root.phase)
        val sway = ampPx * (0.25f + 0.95f * t) * wave
        trunkBuffer[i] = Offset(start.x + cosA * dist + perpX * sway, start.y + sinA * dist + perpY * sway)
    }

    buildSplineIntoPath(trunkBuffer, path)
    val tipPoint = trunkBuffer[steps]
    val pulse = 0.72f + 0.28f * sin(animTime * root.speed * 1.3f + root.phase)

    if ((tipPoint - start).getDistance() > 1f) {
        drawPath(
            path = path,
            color = LiveRed.copy(alpha = root.baseAlpha * 0.16f * pulse),
            style = Stroke(width = (root.baseStrokeDp * 3.0f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = path,
            color = LiveRed.copy(alpha = root.baseAlpha * 0.78f * pulse),
            style = Stroke(width = root.baseStrokeDp.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    root.subBranches.forEach { sub ->
        val attachIdx = (sub.attachT * steps).toInt().coerceIn(1, steps - 1)
        val branchStart = trunkBuffer[attachIdx]
        val branchAngle = root.dirAngleRad + sub.forkAngleOffsetRad
        val bCos = cos(branchAngle)
        val bSin = sin(branchAngle)
        val branchLen = totalLen * sub.lengthFraction
        if (branchLen <= 1f) return@forEach

        val subSteps = subBuffer.size - 1
        for (j in 0..subSteps) {
            val st = j.toFloat() / subSteps.toFloat()
            val bDist = branchLen * st
            val bWave = sin(st * 2.4f * PI.toFloat() - animTime * (root.speed * 1.15f) + sub.phaseOffset)
            val bSway = ampPx * 0.55f * st * bWave
            subBuffer[j] = Offset(
                branchStart.x + bCos * bDist - bSin * bSway,
                branchStart.y + bSin * bDist + bCos * bSway
            )
        }

        buildSplineIntoPath(subBuffer, path)
        val subTip = subBuffer[subSteps]
        val subStroke = root.baseStrokeDp * 0.62f
        if ((subTip - branchStart).getDistance() > 1f) {
            drawPath(
                path = path,
                color = LiveRed.copy(alpha = root.baseAlpha * 0.55f * pulse),
                style = Stroke(width = subStroke.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

private fun buildSplineIntoPath(points: Array<Offset>, path: Path) {
    path.reset()
    if (points.isEmpty()) return
    path.moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size - 1) {
        val current = points[i]
        val next = points[i + 1]
        path.quadraticTo(current.x, current.y, (current.x + next.x) * 0.5f, (current.y + next.y) * 0.5f)
    }
    val last = points[points.size - 1]
    path.lineTo(last.x, last.y)
}

// ---------------------------------------------------------------------------
// 2. Prism Warp Optical Refraction Liquid Glass Surface (Zero Idle Recomposition)
// ---------------------------------------------------------------------------

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    cornerRadius: Dp = 22.dp,
    isHighlighted: Boolean = false,
    accentRimColor: Color = Crimson,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val backdropState = LocalPrismBackdropState.current
    val visualHaptic = LocalVisualHapticState.current

    // Non-state refs avoid recompositions when scrolling or sizing
    val boundsRef = remember { GlassBoundsRef() }
    var pointerTarget by remember { mutableStateOf<Offset?>(null) }
    var isTouched by remember { mutableStateOf(false) }

    val touchXAnim = remember { Animatable(0f) }
    val touchYAnim = remember { Animatable(0f) }
    val touchGlowAnim = remember { Animatable(0f) }
    val highlightAnim = remember { Animatable(if (isHighlighted) 1f else 0f) }

    LaunchedEffect(pointerTarget, isTouched, reducedMotion) {
        val restX = boundsRef.widthPx * 0.24f
        val restY = boundsRef.heightPx * 0.14f
        val target = pointerTarget ?: Offset(restX, restY)
        if (!isTouched && boundsRef.widthPx > 0f && touchXAnim.value == 0f && touchYAnim.value == 0f) {
            touchXAnim.snapTo(restX)
            touchYAnim.snapTo(restY)
        }
        val posSpec = if (reducedMotion) {
            tween<Float>(80)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (isTouched) Spring.StiffnessMedium else Spring.StiffnessLow
            )
        }
        val glowSpec = if (reducedMotion) {
            tween<Float>(80)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        }
        coroutineScope {
            launch { touchXAnim.animateTo(target.x, posSpec) }
            launch { touchYAnim.animateTo(target.y, posSpec) }
            launch { touchGlowAnim.animateTo(if (isTouched) 1f else 0f, glowSpec) }
        }
    }

    LaunchedEffect(isHighlighted, reducedMotion) {
        val spec = if (reducedMotion) tween<Float>(90) else spring(stiffness = Spring.StiffnessMediumLow)
        highlightAnim.animateTo(if (isHighlighted) 1f else 0f, spec)
    }

    val prismShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(PRISM_WARP_GLASS_SHADER_SRC)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val prismBrush = remember(prismShader) {
        prismShader?.let { ShaderBrush(it) }
    }

    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadius.toPx() }
    val rimWidthPx = with(density) { 14.dp.toPx() }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                boundsRef.leftPx = pos.x
                boundsRef.topPx = pos.y
                boundsRef.widthPx = coords.size.width.toFloat()
                boundsRef.heightPx = coords.size.height.toFloat()
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val activeChange = event.changes.firstOrNull { it.pressed }
                        if (activeChange != null) {
                            pointerTarget = activeChange.position
                            isTouched = true
                        } else if (isTouched) {
                            isTouched = false
                            pointerTarget = null
                        }
                    }
                }
            }
            .clip(shape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val baseObsidianBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xB808080C),
                        Color(0xB0040406),
                        Color(0xC6010102)
                    )
                )
                val innerBevelDepthBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Transparent,
                        AmoledBlack.copy(alpha = 0.56f)
                    )
                )
                val fallbackTopGlowBrush = Brush.verticalGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.13f),
                        HighlightWhite.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = (h * 0.44f).coerceAtLeast(1f)
                )
                val clampedCorner = min(cornerPx, min(w, h) * 0.5f)
                val bevelRadius = CornerRadius(clampedCorner, clampedCorner)
                val cornerGlowRadius = (min(w, h) * 0.36f).coerceAtLeast(2f)
                val cornerCyanBrush = Brush.radialGradient(
                    colors = listOf(
                        ChromaticCyanEdge.copy(alpha = 0.26f),
                        HighlightWhite.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(clampedCorner * 0.6f, clampedCorner * 0.6f),
                    radius = cornerGlowRadius
                )
                val cornerRedBrush = Brush.radialGradient(
                    colors = listOf(
                        LiveRed.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = Offset(w - clampedCorner * 0.6f, h - clampedCorner * 0.6f),
                    radius = cornerGlowRadius
                )
                val restingRimBrush = Brush.linearGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.46f),
                        ChromaticCyanEdge.copy(alpha = 0.24f),
                        accentRimColor.copy(alpha = 0.44f),
                        DeepRed.copy(alpha = 0.58f)
                    ),
                    start = Offset.Zero,
                    end = Offset((w * 0.72f).coerceAtLeast(1f), h)
                )
                val activeRimBrush = Brush.linearGradient(
                    colors = listOf(
                        HighlightWhite.copy(alpha = 0.68f),
                        ChromaticCyanEdge.copy(alpha = 0.36f),
                        LiveRed.copy(alpha = 0.80f),
                        DeepRed.copy(alpha = 0.65f)
                    ),
                    start = Offset.Zero,
                    end = Offset((w * 0.72f).coerceAtLeast(1f), h)
                )
                val innerInset = 1.6.dp.toPx()
                val innerCorner = (clampedCorner - innerInset).coerceAtLeast(1f)
                val innerChromaticBrush = Brush.linearGradient(
                    colors = listOf(
                        ChromaticCyanEdge.copy(alpha = 0.38f),
                        Color.Transparent,
                        LiveRed.copy(alpha = 0.28f)
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
                val glintLineBrush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        HighlightWhite.copy(alpha = 0.58f),
                        HighlightWhite.copy(alpha = 0.82f),
                        HighlightWhite.copy(alpha = 0.58f),
                        Color.Transparent
                    )
                )
                val fallbackTouchUnitBrush = Brush.radialGradient(
                    colors = listOf(
                        RootLightRed.copy(alpha = 0.24f),
                        LiveRed.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = 1f
                )
                val innerDepthStroke = Stroke(width = 2.6.dp.toPx())
                val innerLipStroke = Stroke(width = 0.9.dp.toPx())
                val baseRimWidthPx = 1.05.dp.toPx()
                val extraRimWidthPx = 0.35.dp.toPx()
                val lineY = 1.dp.toPx()
                val lineStrokePx = 1.3.dp.toPx()
                val lineInset = min(clampedCorner * 0.62f, w * 0.3f)

                onDrawWithContent {
                    if (w <= 4f || h <= 4f) {
                        drawContent()
                        return@onDrawWithContent
                    }

                    val hFactor = highlightAnim.value.coerceIn(0f, 1f)
                    val tGlow = touchGlowAnim.value.coerceIn(0f, 1f)
                    val jumpProgress = visualHaptic?.let {
                        ((-it.containerTranslationYDp).coerceIn(0f, 4f) / 3.2f)
                    } ?: 0f
                    val touchPos = if (isTouched || tGlow > 0.01f) {
                        Offset(touchXAnim.value, touchYAnim.value)
                    } else {
                        Offset(w * 0.24f, h * 0.14f)
                    }

                    var renderedShader = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        prismShader != null &&
                        prismBrush != null
                    ) {
                        val rootW = (backdropState?.rootWidthPx ?: w).coerceAtLeast(w)
                        val rootH = (backdropState?.rootHeightPx ?: h).coerceAtLeast(h)
                        val parallaxY = ((backdropState?.currentParallax ?: 0f).coerceIn(0f, 1.5f) - 0.5f) * rootH * 0.08f
                        val rootsTime = backdropState?.currentRootsPhase ?: 0f
                        val leftPx = boundsRef.leftPx
                        val topPx = boundsRef.topPx

                        val uniformsFinite = w.isFinite() && h.isFinite() &&
                            rootW > 4f && rootH > 4f &&
                            leftPx.isFinite() && topPx.isFinite() &&
                            clampedCorner.isFinite() && rimWidthPx.isFinite() &&
                            parallaxY.isFinite() && rootsTime.isFinite() &&
                            touchPos.x.isFinite() && touchPos.y.isFinite() &&
                            tGlow.isFinite() && hFactor.isFinite() && jumpProgress.isFinite()

                        if (uniformsFinite) {
                            try {
                                prismShader.setFloatUniform("uResolution", w, h)
                                prismShader.setFloatUniform("uOffsetInRoot", leftPx, topPx)
                                prismShader.setFloatUniform("uRootRes", rootW, rootH)
                                prismShader.setFloatUniform("uCornerRadius", clampedCorner)
                                prismShader.setFloatUniform("uRimWidth", rimWidthPx)
                                prismShader.setFloatUniform("uParallaxY", parallaxY)
                                prismShader.setFloatUniform("uTime", rootsTime)
                                prismShader.setFloatUniform("uTouch", touchPos.x, touchPos.y)
                                prismShader.setFloatUniform("uTouchGlow", tGlow)
                                prismShader.setFloatUniform("uHighlight", hFactor)
                                prismShader.setFloatUniform("uPressJump", jumpProgress)
                                drawRect(brush = prismBrush)
                                renderedShader = true
                            } catch (_: Throwable) {
                                renderedShader = false
                            }
                        }
                    }

                    if (!renderedShader) {
                        drawRect(brush = baseObsidianBrush)
                        drawRoundRect(
                            brush = fallbackTopGlowBrush,
                            alpha = (0.72f + 0.28f * jumpProgress).coerceIn(0f, 1f),
                            cornerRadius = bevelRadius
                        )
                        drawCircle(
                            brush = cornerCyanBrush,
                            alpha = (0.62f + 0.38f * jumpProgress).coerceIn(0f, 1f),
                            radius = cornerGlowRadius,
                            center = Offset(clampedCorner * 0.6f, clampedCorner * 0.6f)
                        )
                        drawCircle(
                            brush = cornerRedBrush,
                            alpha = (0.64f + 0.36f * hFactor).coerceIn(0f, 1f),
                            radius = cornerGlowRadius,
                            center = Offset(w - clampedCorner * 0.6f, h - clampedCorner * 0.6f)
                        )
                        if (tGlow > 0.01f || hFactor > 0.01f) {
                            val touchRadius = (min(w, h) * (0.50f + 0.18f * hFactor)).coerceAtLeast(1f)
                            val fallbackAlpha = (0.30f + 0.55f * tGlow + 0.25f * hFactor).coerceIn(0f, 1f)
                            withTransform({
                                translate(left = touchPos.x, top = touchPos.y)
                                scale(scaleX = touchRadius, scaleY = touchRadius, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = fallbackTouchUnitBrush,
                                    radius = 1f,
                                    center = Offset.Zero,
                                    alpha = fallbackAlpha
                                )
                            }
                        }
                    }

                    // Recessed inner lower shadow framing
                    drawRoundRect(
                        brush = innerBevelDepthBrush,
                        cornerRadius = bevelRadius,
                        style = innerDepthStroke
                    )

                    // Sharp readable card content in the clear optical center
                    drawContent()

                    // Precision Prism Dispersion Outer Rim & Corner Caustic (zero Brush alloc)
                    drawRoundRect(
                        brush = restingRimBrush,
                        alpha = (1f - hFactor * 0.45f).coerceIn(0f, 1f),
                        cornerRadius = bevelRadius,
                        style = Stroke(width = baseRimWidthPx + extraRimWidthPx * hFactor)
                    )
                    if (hFactor > 0.01f || tGlow > 0.01f) {
                        drawRoundRect(
                            brush = activeRimBrush,
                            alpha = maxOf(hFactor, tGlow * 0.65f).coerceIn(0f, 1f),
                            cornerRadius = bevelRadius,
                            style = Stroke(width = baseRimWidthPx + extraRimWidthPx * hFactor)
                        )
                    }

                    // Inner Chromatic Prism Dispersion Lip
                    if (w > 12f && h > 12f) {
                        drawRoundRect(
                            brush = innerChromaticBrush,
                            alpha = (0.62f + 0.28f * tGlow + 0.22f * jumpProgress).coerceIn(0f, 1f),
                            topLeft = Offset(innerInset, innerInset),
                            size = Size((w - innerInset * 2f).coerceAtLeast(1f), (h - innerInset * 2f).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(innerCorner, innerCorner),
                            style = innerLipStroke
                        )
                    }

                    // Top Fresnel Specular Glint
                    if (w - lineInset > lineInset + 1f) {
                        drawLine(
                            brush = glintLineBrush,
                            alpha = (0.64f + 0.26f * tGlow + 0.16f * jumpProgress).coerceIn(0f, 1f),
                            start = Offset(lineInset, lineY),
                            end = Offset(w - lineInset, lineY),
                            strokeWidth = lineStrokePx
                        )
                    }
                }
            }
            .padding(contentPadding),
        content = content
    )
}


// ---------------------------------------------------------------------------
// 3. Circular PLAY Control with Prism Warp Edge + Press-and-Jump Physics
// ---------------------------------------------------------------------------

@Composable
fun LiquidCircularPlayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    orbDiameter: Dp = 50.dp,
    caption: String? = null
) {
    val visualState = rememberVisualHapticState(
        pressedScale = 0.90f,
        pressedIconScale = 0.85f,
        jumpHeightDp = 3.5f,
        jumpExpandScale = 1.040f,
        enabled = enabled
    )
    var touchOffset by remember { mutableStateOf<Offset?>(null) }
    var orbSize by remember { mutableStateOf(IntSize.Zero) }

    val reducedMotion = LocalReducedMotion.current
    val enabledAnim = remember { Animatable(if (enabled) 1f else 0f) }
    LaunchedEffect(enabled, reducedMotion) {
        enabledAnim.animateTo(
            targetValue = if (enabled) 1f else 0f,
            animationSpec = if (reducedMotion) tween(90) else tween(220, easing = FastOutSlowInEasing)
        )
    }

    // Keep State<Float> references and read ONLY inside drawWithCache -> ZERO recompositions on 60fps loop or press!
    val rimAngleState: State<Float>
    val auraPulseState: State<Float>
    if (reducedMotion || !enabled) {
        rimAngleState = remember { mutableFloatStateOf(0f) }
        auraPulseState = remember { mutableFloatStateOf(0.90f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "PlayOrbAmbient")
        rimAngleState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "PlayOrbRimAngle"
        )
        auraPulseState = infiniteTransition.animateFloat(
            initialValue = 0.80f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "PlayOrbAuraPulse"
        )
    }

    val specXAnim = remember { Animatable(0f) }
    val specYAnim = remember { Animatable(0f) }
    LaunchedEffect(touchOffset, orbSize, reducedMotion) {
        val target = touchOffset ?: Offset(orbSize.width * 0.34f, orbSize.height * 0.24f)
        val spec = if (reducedMotion) tween<Float>(80) else spring(stiffness = Spring.StiffnessMediumLow)
        coroutineScope {
            launch { specXAnim.animateTo(target.x, spec) }
            launch { specYAnim.animateTo(target.y, spec) }
        }
    }

    val reusablePlayPath = remember { Path() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Harmonized outer container matches HeaderHistoryButton 48dp minimum touch footprint cleanly
        Box(
            modifier = Modifier.size(orbDiameter + 6.dp),
            contentAlignment = Alignment.Center
        ) {
            // Soft crimson rim aura + one-shot long-press halo pulse (brushes cached!)
            Box(
                modifier = Modifier
                    .size(orbDiameter + 6.dp)
                    .drawWithCache {
                        val r = (size.minDimension / 2f).coerceAtLeast(1f)
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val auraBrush = Brush.radialGradient(
                            colors = listOf(
                                LiveRed.copy(alpha = 0.56f),
                                Crimson.copy(alpha = 0.24f),
                                Color.Transparent
                            ),
                            center = c,
                            radius = r
                        )
                        onDrawBehind {
                            if (size.width <= 1f || size.height <= 1f) return@onDrawBehind
                            val enabledFactor = enabledAnim.value.coerceIn(0f, 1f)
                            val auraPulse = auraPulseState.value
                            val touchGlow = visualState.highlightFactor
                            val glowAlpha = ((0.14f + (0.58f * auraPulse - 0.14f) * enabledFactor) + 0.32f * touchGlow)
                                .coerceIn(0f, 1f)
                            drawCircle(
                                brush = auraBrush,
                                alpha = glowAlpha,
                                radius = r,
                                center = c
                            )

                            val lp = visualState.longPressPulse
                            if (lp > 0.01f && lp < 0.99f) {
                                val ringAlpha = (1f - lp) * 0.78f
                                drawCircle(
                                    color = HighlightWhite.copy(alpha = ringAlpha * 0.85f),
                                    radius = (r * (0.72f + 0.28f * lp)).coerceAtLeast(1f),
                                    center = c,
                                    style = Stroke(width = (2.4f * (1f - lp * 0.55f)).dp.toPx())
                                )
                            }
                        }
                    }
            )

            // Main Circular Prism Glass Play Orb with cached brushes & zero per-frame allocations
            Box(
                modifier = Modifier
                    .size(orbDiameter)
                    .minimumInteractiveComponentSize()
                    .liquidGlassJumpTransform(visualState)
                    .testTag("calculate_play_button")
                    .semantics {
                        contentDescription = if (enabled) {
                            "Calculate firing solution"
                        } else {
                            "Calculate disabled, resolve validation warnings first"
                        }
                    }
                    .onSizeChanged { orbSize = it }
                    .pointerInput(enabled) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val down = event.changes.firstOrNull { it.pressed }
                                touchOffset = if (enabled && down != null) down.position else null
                            }
                        }
                    }
                    .clip(CircleShape)
                    .liquidGlassClickable(
                        enabled = enabled,
                        interactionSource = visualState.interactionSource,
                        indication = ripple(bounded = true, color = RootLightRed),
                        role = Role.Button,
                        tapHapticType = null, // CALCULATION_SUCCESS telemetry emitted once by ViewModel
                        visualState = visualState,
                        onClick = onClick
                    )
                    .drawWithCache {
                        val r = size.minDimension / 2f
                        if (r <= 2f) {
                            return@drawWithCache onDrawBehind {}
                        }
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val enabledBaseBrush = Brush.radialGradient(
                            colors = listOf(Color(0xE622050C), Color(0xEE0D0406), Color(0xFA030304)),
                            center = c,
                            radius = r
                        )
                        val disabledBaseBrush = Brush.radialGradient(
                            colors = listOf(Color(0xCC111114), Color(0xE6060608), Color(0xFA030304)),
                            center = c,
                            radius = r
                        )
                        val coreRedGlowBrush = Brush.radialGradient(
                            colors = listOf(
                                LiveRed.copy(alpha = 0.40f),
                                Crimson.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = c,
                            radius = (r * 0.92f).coerceAtLeast(1f)
                        )
                        val topArcSpecBrush = Brush.verticalGradient(
                            colors = listOf(
                                HighlightWhite.copy(alpha = 0.28f),
                                HighlightWhite.copy(alpha = 0.04f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = (size.height * 0.48f).coerceAtLeast(1f)
                        )
                        // Cached unit-space specular spotlight -> zero per-frame Brush allocation on press
                        val specUnitBrush = Brush.radialGradient(
                            colors = listOf(
                                RootLightRed.copy(alpha = 0.34f),
                                LiveRed.copy(alpha = 0.18f),
                                Color.Transparent
                            ),
                            center = Offset.Zero,
                            radius = 1f
                        )
                        val innerChromaticRingBrush = Brush.linearGradient(
                            colors = listOf(
                                ChromaticCyanEdge.copy(alpha = 0.36f),
                                Color.Transparent,
                                LiveRed.copy(alpha = 0.34f)
                            )
                        )
                        val activeSweepRimBrush = Brush.sweepGradient(
                            colors = listOf(
                                HighlightWhite.copy(alpha = 0.84f),
                                LiveRed.copy(alpha = 0.86f),
                                DeepRed.copy(alpha = 0.40f),
                                ChromaticCyanEdge.copy(alpha = 0.46f),
                                HighlightWhite.copy(alpha = 0.84f)
                            ),
                            center = c
                        )
                        val disabledRimBrush = Brush.sweepGradient(
                            colors = listOf(
                                SecondaryText.copy(alpha = 0.26f),
                                MutedText.copy(alpha = 0.14f),
                                SecondaryText.copy(alpha = 0.20f),
                                MutedText.copy(alpha = 0.14f),
                                SecondaryText.copy(alpha = 0.26f)
                            ),
                            center = c
                        )
                        val enabledPlayFillBrush = Brush.verticalGradient(
                            colors = listOf(RootLightRed, LiveRed, Crimson)
                        )
                        val disabledPlayFillBrush = Brush.verticalGradient(
                            colors = listOf(
                                SecondaryText.copy(alpha = 0.45f),
                                MutedText.copy(alpha = 0.40f),
                                MutedText.copy(alpha = 0.35f)
                            )
                        )
                        val enabledPlayEdgeBrush = Brush.verticalGradient(
                            colors = listOf(HighlightWhite.copy(alpha = 0.88f), LiveRed.copy(alpha = 0.62f))
                        )
                        val disabledPlayEdgeBrush = Brush.verticalGradient(
                            colors = listOf(HighlightWhite.copy(alpha = 0.24f), Color.Transparent)
                        )
                        val innerRingRadius = (r - 2.2.dp.toPx()).coerceAtLeast(1f)
                        val rimRadius = (r - 0.85.dp.toPx()).coerceAtLeast(1f)
                        val innerRingStroke = Stroke(width = 0.9.dp.toPx())
                        val rimStrokeBasePx = 1.1.dp.toPx()
                        val playOutlineStroke = Stroke(width = 0.95.dp.toPx(), join = StrokeJoin.Round)
                        val glowStrokePx = 3.8.dp.toPx()
                        val specR = (r * 0.72f).coerceAtLeast(1f)

                        onDrawBehind {
                            val enabledFactor = enabledAnim.value.coerceIn(0f, 1f)
                            val touchGlow = visualState.highlightFactor
                            val jumpBoost = (-visualState.containerTranslationYDp).coerceIn(0f, 4f) / 3.5f
                            val rimAngle = rimAngleState.value
                            val activeSpecular = Offset(specXAnim.value, specYAnim.value)

                            drawCircle(brush = disabledBaseBrush, radius = r, center = c)
                            if (enabledFactor > 0.01f) {
                                drawCircle(brush = enabledBaseBrush, alpha = enabledFactor, radius = r, center = c)
                                drawCircle(
                                    brush = coreRedGlowBrush,
                                    alpha = ((0.58f + 0.38f * touchGlow) * enabledFactor).coerceIn(0f, 1f),
                                    radius = r * 0.92f,
                                    center = c
                                )
                            }

                            drawCircle(
                                brush = topArcSpecBrush,
                                alpha = (0.48f + 0.28f * enabledFactor + 0.24f * touchGlow).coerceIn(0f, 1f),
                                radius = r * 0.94f,
                                center = c
                            )

                            if (touchGlow > 0.02f) {
                                withTransform({
                                    translate(left = activeSpecular.x, top = activeSpecular.y)
                                    scale(scaleX = specR, scaleY = specR, pivot = Offset.Zero)
                                }) {
                                    drawCircle(
                                        brush = specUnitBrush,
                                        alpha = touchGlow.coerceIn(0f, 1f),
                                        radius = 1f,
                                        center = Offset.Zero
                                    )
                                }
                            }

                            drawCircle(
                                brush = innerChromaticRingBrush,
                                alpha = (0.52f + 0.32f * jumpBoost + 0.14f * enabledFactor).coerceIn(0f, 1f),
                                radius = innerRingRadius,
                                center = c,
                                style = innerRingStroke
                            )

                            rotate(degrees = rimAngle + 28f * touchGlow, pivot = c) {
                                val rimStroke = Stroke(width = rimStrokeBasePx + 0.42f * touchGlow * rimStrokeBasePx)
                                if (enabledFactor < 0.99f) {
                                    drawCircle(
                                        brush = disabledRimBrush,
                                        alpha = 1f - enabledFactor,
                                        radius = rimRadius,
                                        center = c,
                                        style = rimStroke
                                    )
                                }
                                if (enabledFactor > 0.01f) {
                                    drawCircle(
                                        brush = activeSweepRimBrush,
                                        alpha = enabledFactor,
                                        radius = rimRadius,
                                        center = c,
                                        style = rimStroke
                                    )
                                }
                            }

                            val lp = visualState.longPressPulse
                            if (lp > 0.01f && lp < 0.99f) {
                                val innerAlpha = (1f - lp) * 0.50f
                                val waveRadius = (r * (0.2f + 0.8f * lp)).coerceAtLeast(1f)
                                drawCircle(
                                    color = RootLightRed.copy(alpha = innerAlpha * 0.48f),
                                    radius = waveRadius,
                                    center = c
                                )
                            }

                            // Optically centered luminous Play triangle balanced at geometric centroid +0.08r
                            val iconRadius = r * 0.38f * visualState.iconScale
                            val pressNudge = 0.9.dp.toPx() * (touchGlow + lp * 0.5f)
                            val shiftX = iconRadius * 0.08f + pressNudge
                            reusablePlayPath.reset()
                            reusablePlayPath.moveTo(c.x - iconRadius * 0.52f + shiftX, c.y - iconRadius * 0.68f)
                            reusablePlayPath.lineTo(c.x + iconRadius * 0.72f + shiftX, c.y)
                            reusablePlayPath.lineTo(c.x - iconRadius * 0.52f + shiftX, c.y + iconRadius * 0.68f)
                            reusablePlayPath.close()

                            if (enabledFactor > 0.01f) {
                                drawPath(
                                    path = reusablePlayPath,
                                    color = LiveRed.copy(alpha = ((0.34f + 0.26f * touchGlow) * enabledFactor).coerceIn(0f, 1f)),
                                    style = Stroke(width = glowStrokePx * (1f + 0.25f * touchGlow), join = StrokeJoin.Round)
                                )
                            }

                            drawPath(
                                path = reusablePlayPath,
                                brush = if (enabledFactor >= 0.5f) enabledPlayFillBrush else disabledPlayFillBrush
                            )

                            drawPath(
                                path = reusablePlayPath,
                                brush = if (enabledFactor >= 0.5f) enabledPlayEdgeBrush else disabledPlayEdgeBrush,
                                style = playOutlineStroke
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {}
        }

        if (!caption.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (enabled) caption else "INVALID",
                style = OscTextStyles.MicroLabel,
                color = if (enabled) HighlightWhite.copy(alpha = 0.85f) else LiveRed.copy(alpha = 0.85f)
            )
        }
    }
}
