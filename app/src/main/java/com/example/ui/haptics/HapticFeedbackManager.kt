package com.example.ui.haptics

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HighlightWhite
import com.example.ui.theme.LiveRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
 * Physical visual-haptic animation state for an interactive Liquid Glass surface & its icon.
 */
@Stable
class VisualHapticState(
    val interactionSource: MutableInteractionSource,
    private val scope: CoroutineScope,
    private val pressedScale: Float,
    private val pressedIconScale: Float,
    val reducedMotion: Boolean
) {
    private val scaleAnim = Animatable(1f)
    private val iconScaleAnim = Animatable(1f)
    private val pulseAnim = Animatable(0f)

    var isPressedState by mutableStateOf(false)
        internal set
    var longPressPulseTrigger by mutableIntStateOf(0)
        private set

    private var scaleJob: Job? = null
    private var iconJob: Job? = null
    private var pulseJob: Job? = null

    val containerScale: Float get() = scaleAnim.value
    val iconScale: Float get() = iconScaleAnim.value
    val longPressPulse: Float get() = pulseAnim.value

    internal fun onPressChanged(pressed: Boolean) {
        isPressedState = pressed
        scaleJob?.cancel()
        iconJob?.cancel()

        if (reducedMotion) {
            scaleJob = scope.launch { scaleAnim.snapTo(1f) }
            iconJob = scope.launch { iconScaleAnim.snapTo(1f) }
            return
        }

        if (pressed) {
            scaleJob = scope.launch {
                scaleAnim.animateTo(
                    targetValue = pressedScale,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessHigh
                    )
                )
            }
            iconJob = scope.launch {
                iconScaleAnim.animateTo(
                    targetValue = pressedIconScale,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessHigh
                    )
                )
            }
        } else {
            // Subtle physical rebound on release without cartoon overshoot
            scaleJob = scope.launch {
                scaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.56f,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            iconJob = scope.launch {
                iconScaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.50f,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }

    /**
     * Triggers ONE crisp visual glass pulse + brief expand-and-settle when long-press is recognized.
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

        // Brief tactile optical expand on icon + surface during long press recognition
        iconJob?.cancel()
        iconJob = scope.launch {
            iconScaleAnim.animateTo(
                targetValue = 1.14f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            iconScaleAnim.animateTo(
                targetValue = if (isPressedState) pressedIconScale else 1f,
                animationSpec = spring(
                    dampingRatio = 0.56f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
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
    pressedScale: Float = 0.955f,
    pressedIconScale: Float = 0.88f,
    enabled: Boolean = true
): VisualHapticState {
    val manager = rememberHapticFeedbackManager()
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val reducedMotion = remember(manager) { manager.isReducedMotionEnabled() }

    val state = remember(interactionSource, scope, pressedScale, pressedIconScale, reducedMotion) {
        VisualHapticState(
            interactionSource = interactionSource,
            scope = scope,
            pressedScale = pressedScale,
            pressedIconScale = pressedIconScale,
            reducedMotion = reducedMotion
        )
    }

    val isPressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(isPressed, enabled) {
        state.onPressChanged(isPressed && enabled)
        if (!isPressed) {
            // Ensure interaction state resets cleanly when finger lifts or cancels
            if (state.longPressPulse >= 1f) {
                state.resetPulseState()
            }
        }
    }

    return state
}

@Composable
fun VisualHapticState.animatedHighlightFactor(enabled: Boolean = true): Float {
    val factor by animateFloatAsState(
        targetValue = if (isPressedState && enabled) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(90)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "VisualHapticHighlight"
    )
    return factor
}

/**
 * Draws a subtle one-shot Liquid Glass pulse ring + inner highlight bloom when [VisualHapticState.longPressPulse] is active.
 */
fun Modifier.liquidGlassPulseOverlay(
    visualState: VisualHapticState,
    cornerRadius: Dp = 18.dp,
    pulseColor: Color = LiveRed
): Modifier = this.drawWithContent {
    drawContent()
    val p = visualState.longPressPulse
    if (p > 0.01f && p < 0.99f && size.width > 2f && size.height > 2f) {
        val alpha = (1f - p) * 0.55f
        val rPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
        val center = Offset(size.width / 2f, size.height / 2f)
        val rippleRadius = (size.maxDimension * (0.25f + 0.55f * p)).coerceAtLeast(1f)

        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    HighlightWhite.copy(alpha = alpha * 0.35f),
                    pulseColor.copy(alpha = alpha * 0.45f),
                    Color.Transparent
                ),
                center = center,
                radius = rippleRadius
            ),
            cornerRadius = CornerRadius(rPx, rPx)
        )

        drawRoundRect(
            color = HighlightWhite.copy(alpha = alpha * 0.85f),
            cornerRadius = CornerRadius(rPx, rPx),
            style = Stroke(width = (1.8f * (1f - p * 0.5f)).dp.toPx())
        )
    }
}

/**
 * Unified clickable + single long-press gesture modifier for Liquid Glass controls (visual feedback only).
 *
 * - Touch-down drives [VisualHapticState] spring scale + highlight shift via [interactionSource].
 * - Short tap fires [onClick] and records visual event telemetry once.
 * - Long-press fires ONE [VisualHapticState.triggerVisualPulse] + optional [onLongClick] when recognized,
 *   never repeating while held, and resets on release or cancellation.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.liquidGlassClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource,
    indication: Indication?,
    role: Role? = Role.Button,
    tapHapticType: HapticEventType? = HapticEventType.TAP,
    visualState: VisualHapticState? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val hapticManager = rememberHapticFeedbackManager()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val isPressed by interactionSource.collectIsPressedAsState()
    var longPressFiredInGesture by remember { mutableStateOf(false) }

    LaunchedEffect(isPressed) {
        if (!isPressed) {
            longPressFiredInGesture = false
        }
    }

    this.combinedClickable(
        enabled = enabled,
        interactionSource = interactionSource,
        indication = indication,
        role = role,
        onLongClick = {
            if (!longPressFiredInGesture) {
                longPressFiredInGesture = true
                hapticManager.performLongPress()
                visualState?.triggerVisualPulse()
                currentOnLongClick?.invoke()
            }
        },
        onClick = {
            longPressFiredInGesture = false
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
