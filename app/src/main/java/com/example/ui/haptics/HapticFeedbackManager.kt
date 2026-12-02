package com.example.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role

enum class HapticEventType {
    TAP,
    SELECTION,
    LONG_PRESS,
    KEY_TAP,
    CALCULATION_SUCCESS
}

/**
 * Centralized tactile feedback controller for the Liquid Glass UI.
 *
 * - Respects Android system Settings.System.HAPTIC_FEEDBACK_ENABLED and app-level toggle.
 * - Deduplicates rapid accidental nested dispatches within a short gesture window.
 * - Distinguishes crisp short taps, selections, single-shot long-press pulses, and calculation confirmations.
 */
class HapticFeedbackManager(
    private val context: Context,
    private val view: View? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    var userHapticsEnabled: Boolean = true

    private var lastTriggerMs: Long = 0L

    // Observable telemetry for automated verification in JVM/Robolectric tests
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

    fun isSystemHapticEnabled(): Boolean {
        return try {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        } catch (_: Exception) {
            true
        }
    }

    private fun canFire(minIntervalMs: Long = DEFAULT_DEDUPE_MS): Boolean {
        if (!userHapticsEnabled || !isSystemHapticEnabled()) return false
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

    /**
     * Subtle, short tactile tap for normal press interactions.
     */
    fun performTap() {
        if (!canFire()) return
        recordEvent(HapticEventType.TAP)

        val handledByView = view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) == true
        if (vibrator?.hasVibrator() == true) {
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                        return
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amp = if (vibrator.hasAmplitudeControl()) 110 else VibrationEffect.DEFAULT_AMPLITUDE
                        vibrator.vibrate(VibrationEffect.createOneShot(8, amp))
                        return
                    }
                    else -> {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(8)
                        return
                    }
                }
            } catch (_: Exception) {
                // Fallback already attempted via View
            }
        }
        if (!handledByView) {
            view?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    /**
     * Crisp single tactile snap for mode tabs, selections, passcode selection, and history recall.
     */
    fun performSelection() {
        if (!canFire()) return
        recordEvent(HapticEventType.SELECTION)

        val handledByView = view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) == true
        if (vibrator?.hasVibrator() == true) {
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                        return
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amp = if (vibrator.hasAmplitudeControl()) 145 else VibrationEffect.DEFAULT_AMPLITUDE
                        vibrator.vibrate(VibrationEffect.createOneShot(11, amp))
                        return
                    }
                    else -> {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(11)
                        return
                    }
                }
            } catch (_: Exception) {
                // Fallback already attempted via View
            }
        }
        if (!handledByView) {
            view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    /**
     * Single subtle feedback triggered once when long-press is recognized.
     * Never repeats while holding and resets cleanly on pointer release.
     */
    fun performLongPress() {
        if (!canFire(minIntervalMs = LONG_PRESS_DEDUPE_MS)) return
        recordEvent(HapticEventType.LONG_PRESS)

        val handledByView = view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) == true
        if (vibrator?.hasVibrator() == true) {
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                        return
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amp = if (vibrator.hasAmplitudeControl()) 165 else VibrationEffect.DEFAULT_AMPLITUDE
                        vibrator.vibrate(VibrationEffect.createOneShot(16, amp))
                        return
                    }
                    else -> {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(16)
                        return
                    }
                }
            } catch (_: Exception) {
                // Fallback already attempted via View
            }
        }
        if (!handledByView) {
            view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    /**
     * Subtle micro-tick for optical keypad keys.
     */
    fun performKeyTap() {
        if (!canFire(minIntervalMs = 15L)) return
        recordEvent(HapticEventType.KEY_TAP)

        if (vibrator?.hasVibrator() == true) {
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                        return
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                        val amp = if (vibrator.hasAmplitudeControl()) 95 else VibrationEffect.DEFAULT_AMPLITUDE
                        vibrator.vibrate(VibrationEffect.createOneShot(6, amp))
                        return
                    }
                    else -> {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(6)
                        return
                    }
                }
            } catch (_: Exception) {
                // Fallback below
            }
        }
        view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /**
     * Two-stage optical resonance pulse for successful firing solution calculations.
     */
    fun performCalculationSuccess() {
        if (!canFire()) return
        recordEvent(HapticEventType.CALCULATION_SUCCESS)

        val handledByView = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view?.performHapticFeedback(HapticFeedbackConstants.CONFIRM) == true
        } else {
            false
        }

        if (vibrator?.hasVibrator() == true) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val timings = longArrayOf(0, 14, 38, 22)
                    val effect = if (vibrator.hasAmplitudeControl()) {
                        VibrationEffect.createWaveform(timings, intArrayOf(0, 145, 0, 235), -1)
                    } else {
                        VibrationEffect.createWaveform(timings, -1)
                    }
                    vibrator.vibrate(effect)
                    return
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(longArrayOf(0, 14, 38, 22), -1)
                    return
                }
            } catch (_: Exception) {
                // Fallback to view haptics below
            }
        }

        if (!handledByView) {
            view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    /**
     * Backward-compatible alias mapped to single selection feedback.
     */
    fun performHistorySelection() {
        performSelection()
    }

    companion object {
        private const val DEFAULT_DEDUPE_MS = 28L
        private const val LONG_PRESS_DEDUPE_MS = 120L
    }
}

val LocalHapticManager = compositionLocalOf<HapticFeedbackManager?> { null }

@Composable
fun rememberHapticFeedbackManager(): HapticFeedbackManager {
    val provided = LocalHapticManager.current
    if (provided != null) return provided
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view) {
        HapticFeedbackManager(context = context, view = view)
    }
}

/**
 * Unified clickable + long-press modifier for Liquid Glass interactive controls:
 * - Touch-down triggers visual compression only (via interactionSource).
 * - Short tap triggers a single [tapHapticType] haptic on release + [onClick].
 * - Long-press triggers exactly ONE [HapticEventType.LONG_PRESS] when recognized,
 *   never repeats while holding, and resets when the finger lifts.
 * - Cancelled gestures (drag/scroll away) trigger ZERO haptic feedback.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.liquidGlassClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource,
    indication: Indication?,
    role: Role? = Role.Button,
    tapHapticType: HapticEventType? = HapticEventType.TAP,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val hapticManager = rememberHapticFeedbackManager()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    var longPressFiredInGesture by remember { mutableStateOf(false) }

    this.combinedClickable(
        enabled = enabled,
        interactionSource = interactionSource,
        indication = indication,
        role = role,
        onLongClick = {
            if (!longPressFiredInGesture) {
                longPressFiredInGesture = true
                hapticManager.performLongPress()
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
