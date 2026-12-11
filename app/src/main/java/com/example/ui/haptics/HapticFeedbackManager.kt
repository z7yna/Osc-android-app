package com.example.ui.haptics

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LiveRed
import com.example.ui.theme.RootLightRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class HapticEventType {
    TAP,
    SELECTION,
    LONG_PRESS,
    KEY_TAP,
    CALCULATION_SUCCESS
}

/**
 * Pure VISUAL haptic feedback controller for Liquid Glass physicality.
 *
 * Strictly zero physical phone vibration: does NOT access Vibrator, VibrationEffect,
 * or View.performHapticFeedback. Respects system reduced-motion accessibility settings
 * and provides observable event telemetry for testing.
 */
class HapticFeedbackManager(
    private val context: Context,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private var lastTriggerMs: Long = 0L

    var tapCount: Int = 0
        private set
    var selectionCount: Int = 0
        private set
    var longPressCount: Int = 0
        private set
    var keyTapCount: Int = 0
        private set
    var calculationSuccessCount: Int = 0
        private set
    var totalDispatchedCount: Int = 0
        private set
    var lastEvent: HapticEventType? = null
        private set

    fun resetTelemetry() {
        tapCount = 0
        selectionCount = 0
        longPressCount = 0
        keyTapCount = 0
        calculationSuccessCount = 0
        totalDispatchedCount = 0
        lastEvent = null
        lastTriggerMs = 0L
    }

    /**
     * Checks Android accessibility / developer animator scale to honor reduced motion preferences.
     */
    fun isReducedMotionEnabled(): Boolean {
        return try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }

    private fun canFire(minIntervalMs: Long = DEFAULT_DEDUPE_MS): Boolean {
        val now = clockMs()
        if (lastTriggerMs != 0L && (now - lastTriggerMs) < minIntervalMs) {
            return false
        }
        lastTriggerMs = now
        return true
    }

    private fun recordEvent(type: HapticEventType) {
        lastEvent = type
        totalDispatchedCount++
        when (type) {
            HapticEventType.TAP -> tapCount++
            HapticEventType.SELECTION -> selectionCount++
            HapticEventType.LONG_PRESS -> longPressCount++
            HapticEventType.KEY_TAP -> keyTapCount++
            HapticEventType.CALCULATION_SUCCESS -> calculationSuccessCount++
        }
    }

    fun performTap() {
        if (!canFire()) return
        recordEvent(HapticEventType.TAP)
    }

    fun performSelection() {
        if (!canFire()) return
        recordEvent(HapticEventType.SELECTION)
    }

    fun performLongPress() {
        if (!canFire(minIntervalMs = LONG_PRESS_DEDUPE_MS)) return
        recordEvent(HapticEventType.LONG_PRESS)
    }

    fun performKeyTap() {
        if (!canFire(minIntervalMs = 15L)) return
        recordEvent(HapticEventType.KEY_TAP)
    }

    fun performCalculationSuccess() {
        if (!canFire()) return
        recordEvent(HapticEventType.CALCULATION_SUCCESS)
    }

    fun performHistorySelection() {
        performSelection()
    }

    companion object {
        private const val DEFAULT_DEDUPE_MS = 24L
        private const val LONG_PRESS_DEDUPE_MS = 120L
    }
}

val LocalHapticManager = compositionLocalOf<HapticFeedbackManager?> { null }
val LocalVisualHapticState = compositionLocalOf<VisualHapticState?> { null }

@Composable
fun rememberHapticFeedbackManager(): HapticFeedbackManager {
    val provided = LocalHapticManager.current
    if (provided != null) return provided
    val context = LocalContext.current
    return remember(context) {
        HapticFeedbackManager(context = context)
    }
}

/**
 * Physical visual-haptic press-and-jump animation state for an interactive Liquid Glass surface & icon.
 *
 * All motion properties are backed by [Animatable] and read strictly inside graphicsLayer/DrawScope
 * so physical touch compression, upward jump, reflection surge, and settle trigger ZERO recompositions.
 */
@Stable
class VisualHapticState(
    val interactionSource: MutableInteractionSource,
    private val scope: CoroutineScope,
    private val pressedScale: Float,
    private val pressedIconScale: Float,
    private val jumpHeightDp: Float,
    private val jumpExpandScale: Float,
    val reducedMotion: Boolean
) {
    private val scaleAnim = Animatable(1f)
    private val jumpYAnim = Animatable(0f)
    private val iconScaleAnim = Animatable(1f)
    private val highlightAnim = Animatable(0f)
    private val pulseAnim = Animatable(0f)

    var isPressedState by mutableStateOf(false)
        internal set
    var longPressPulseTrigger by mutableIntStateOf(0)
        private set

    internal var longPressFiredInGesture: Boolean = false
    private var jumpFiredForCurrentTouch: Boolean = false
    private var motionJob: Job? = null
    private var pulseJob: Job? = null

    val containerScale: Float get() = scaleAnim.value
    val containerTranslationYDp: Float get() = jumpYAnim.value
    val iconScale: Float get() = iconScaleAnim.value
    val highlightFactor: Float get() = highlightAnim.value.coerceIn(0f, 1.25f)
    val longPressPulse: Float get() = pulseAnim.value

    internal fun onPressStart() {
        isPressedState = true
        longPressFiredInGesture = false
        jumpFiredForCurrentTouch = false
        motionJob?.cancel()

        if (reducedMotion) {
            motionJob = scope.launch {
                scaleAnim.snapTo(1f)
                jumpYAnim.snapTo(0f)
                iconScaleAnim.snapTo(1f)
                highlightAnim.animateTo(0.75f, tween(80))
            }
            return
        }

        motionJob = scope.launch {
            // Phase 1: Immediate tactile glass compression into the surface
            coroutineScope {
                launch {
                    scaleAnim.animateTo(
                        targetValue = pressedScale,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessHigh
                        )
                    )
                }
                launch {
                    jumpYAnim.animateTo(
                        targetValue = 1.15f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessHigh
                        )
                    )
                }
                launch {
                    iconScaleAnim.animateTo(
                        targetValue = pressedIconScale,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessHigh
                        )
                    )
                }
                launch {
                    highlightAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            }

            // Hold briefly at compressed depth before executing a single clean jump on held press
            delay(92L)
            if (isPressedState && !jumpFiredForCurrentTouch) {
                jumpFiredForCurrentTouch = true
                executeUpwardJump(settleToPoise = true)
            }
        }
    }

    internal fun onPressRelease(cancelled: Boolean) {
        isPressedState = false
        longPressFiredInGesture = false
        motionJob?.cancel()

        if (reducedMotion) {
            motionJob = scope.launch {
                scaleAnim.snapTo(1f)
                jumpYAnim.snapTo(0f)
                iconScaleAnim.snapTo(1f)
                highlightAnim.animateTo(0f, tween(90))
            }
            return
        }

        if (cancelled) {
            jumpFiredForCurrentTouch = false
            motionJob = scope.launch {
                settleBackToRest()
            }
            return
        }

        motionJob = scope.launch {
            if (!jumpFiredForCurrentTouch) {
                // Short tap released before 92ms hold: deliver crisp compress->upward jump->settle!
                jumpFiredForCurrentTouch = true
                executeUpwardJump(settleToPoise = false)
            } else {
                // Already jumped once during hold/long-press: settle smoothly back to origin
                settleBackToRest()
            }
        }
    }

    private suspend fun executeUpwardJump(settleToPoise: Boolean) {
        coroutineScope {
            launch {
                jumpYAnim.animateTo(
                    targetValue = -jumpHeightDp,
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = 580f
                    )
                )
            }
            launch {
                scaleAnim.animateTo(
                    targetValue = jumpExpandScale,
                    animationSpec = spring(
                        dampingRatio = 0.60f,
                        stiffness = 560f
                    )
                )
            }
            launch {
                iconScaleAnim.animateTo(
                    targetValue = 1f + (jumpExpandScale - 1f) * 2.1f,
                    animationSpec = spring(
                        dampingRatio = 0.56f,
                        stiffness = 580f
                    )
                )
            }
            launch {
                highlightAnim.animateTo(
                    targetValue = 1.15f,
                    animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing)
                )
            }
        }

        if (settleToPoise && isPressedState) {
            coroutineScope {
                launch {
                    jumpYAnim.animateTo(-jumpHeightDp * 0.38f, spring(dampingRatio = 0.78f, stiffness = 380f))
                }
                launch {
                    scaleAnim.animateTo(1.008f, spring(dampingRatio = 0.78f, stiffness = 380f))
                }
                launch {
                    iconScaleAnim.animateTo(1.015f, spring(dampingRatio = 0.78f, stiffness = 380f))
                }
                launch {
                    highlightAnim.animateTo(0.82f, tween(140, easing = FastOutSlowInEasing))
                }
            }
        } else {
            settleBackToRest()
        }
    }

    private suspend fun settleBackToRest() {
        coroutineScope {
            launch {
                jumpYAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = 400f
                    )
                )
            }
            launch {
                scaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.68f,
                        stiffness = 410f
                    )
                )
            }
            launch {
                iconScaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = 430f
                    )
                )
            }
            launch {
                highlightAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    /**
     * Triggers ONE crisp visual glass pulse + subtle icon expand when long-press is recognized,
     * never repeating the jump while held.
     */
    fun triggerVisualPulse() {
        longPressPulseTrigger++
        if (reducedMotion) return

        pulseJob?.cancel()
        pulseJob = scope.launch {
            pulseAnim.snapTo(0f)
            pulseAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
            pulseAnim.snapTo(0f)
        }
    }

    fun resetPulseState() {
        pulseJob?.cancel()
        scope.launch {
            pulseAnim.snapTo(0f)
        }
    }
}

@Composable
fun rememberVisualHapticState(
    pressedScale: Float = 0.945f,
    pressedIconScale: Float = 0.87f,
    jumpHeightDp: Float = 3.2f,
    jumpExpandScale: Float = 1.028f,
    enabled: Boolean = true
): VisualHapticState {
    val manager = rememberHapticFeedbackManager()
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val reducedMotion = remember(manager) { manager.isReducedMotionEnabled() }

    val state = remember(
        interactionSource,
        scope,
        pressedScale,
        pressedIconScale,
        jumpHeightDp,
        jumpExpandScale,
        reducedMotion
    ) {
        VisualHapticState(
            interactionSource = interactionSource,
            scope = scope,
            pressedScale = pressedScale,
            pressedIconScale = pressedIconScale,
            jumpHeightDp = jumpHeightDp,
            jumpExpandScale = jumpExpandScale,
            reducedMotion = reducedMotion
        )
    }

    LaunchedEffect(interactionSource, enabled) {
        if (!enabled) {
            state.onPressRelease(cancelled = true)
            return@LaunchedEffect
        }
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> state.onPressStart()
                is PressInteraction.Release -> {
                    state.onPressRelease(cancelled = false)
                    if (state.longPressPulse >= 1f) {
                        state.resetPulseState()
                    }
                }
                is PressInteraction.Cancel -> {
                    state.onPressRelease(cancelled = true)
                    state.resetPulseState()
                }
            }
        }
    }

    return state
}

/**
 * Returns the animated highlight factor without forcing new Compose state allocations;
 * prefer reading [VisualHapticState.highlightFactor] directly inside DrawScope where possible.
 */
fun VisualHapticState.animatedHighlightFactor(enabled: Boolean = true): Float {
    return if (enabled) highlightFactor else 0f
}

/**
 * Applies physical press compression, upward jump translationY, and expansion scale on a single GPU layer
 * with zero recomposition per frame.
 */
fun Modifier.liquidGlassJumpTransform(visualState: VisualHapticState): Modifier = this.graphicsLayer {
    scaleX = visualState.containerScale
    scaleY = visualState.containerScale
    translationY = visualState.containerTranslationYDp.dp.toPx()
}

/**
 * Draws a subtle one-shot Liquid Glass pulse ring + inner highlight bloom when [VisualHapticState.longPressPulse] is active.
 */
fun Modifier.liquidGlassPulseOverlay(
    visualState: VisualHapticState,
    cornerRadius: Dp = 18.dp,
    pulseColor: Color = LiveRed
): Modifier = this.drawWithCache {
    val w = size.width
    val h = size.height
    if (w <= 2f || h <= 2f) {
        return@drawWithCache onDrawWithContent { drawContent() }
    }
    val rPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
    val cr = CornerRadius(rPx, rPx)
    val center = Offset(w * 0.5f, h * 0.5f)
    val maxDim = size.maxDimension
    val unitPulseBrush = Brush.radialGradient(
        colors = listOf(
            RootLightRed.copy(alpha = 0.34f),
            pulseColor.copy(alpha = 0.42f),
            Color.Transparent
        ),
        center = Offset.Zero,
        radius = 1f
    )
    onDrawWithContent {
        drawContent()
        val p = visualState.longPressPulse
        if (p > 0.01f && p < 0.99f) {
            val alpha = ((1f - p) * 0.55f).coerceIn(0f, 1f)
            val rippleRadius = (maxDim * (0.25f + 0.55f * p)).coerceAtLeast(1f)
            withTransform({
                translate(left = center.x, top = center.y)
                scale(scaleX = rippleRadius, scaleY = rippleRadius, pivot = Offset.Zero)
            }) {
                drawCircle(
                    brush = unitPulseBrush,
                    radius = 1f,
                    center = Offset.Zero,
                    alpha = alpha
                )
            }
            drawRoundRect(
                color = RootLightRed.copy(alpha = (alpha * 0.80f).coerceIn(0f, 1f)),
                cornerRadius = cr,
                style = Stroke(width = (1.6f * (1f - p * 0.5f)).dp.toPx())
            )
        }
    }
}

/**
 * Unified clickable + single long-press gesture modifier for Liquid Glass controls (visual feedback only).
 * Avoids Modifier.composed overhead and duplicate interaction collectors.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.liquidGlassClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource,
    indication: Indication?,
    role: Role? = Role.Button,
    tapHapticType: HapticEventType? = HapticEventType.TAP,
    visualState: VisualHapticState? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val hapticManager = rememberHapticFeedbackManager()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val fallbackGuard = remember { booleanArrayOf(false) }

    return this.combinedClickable(
        enabled = enabled,
        interactionSource = interactionSource,
        indication = indication,
        role = role,
        onLongClick = {
            val alreadyFired = visualState?.longPressFiredInGesture ?: fallbackGuard[0]
            if (!alreadyFired) {
                if (visualState != null) {
                    visualState.longPressFiredInGesture = true
                } else {
                    fallbackGuard[0] = true
                }
                hapticManager.performLongPress()
                visualState?.triggerVisualPulse()
                currentOnLongClick?.invoke()
            }
        },
        onClick = {
            if (visualState != null) {
                visualState.longPressFiredInGesture = false
            } else {
                fallbackGuard[0] = false
            }
            when (tapHapticType) {
                HapticEventType.TAP -> hapticManager.performTap()
                HapticEventType.SELECTION -> hapticManager.performSelection()
                HapticEventType.KEY_TAP -> hapticManager.performKeyTap()
                HapticEventType.LONG_PRESS -> hapticManager.performLongPress()
                HapticEventType.CALCULATION_SUCCESS -> hapticManager.performCalculationSuccess()
                null -> Unit
            }
            currentOnClick()
        }
    )
}
