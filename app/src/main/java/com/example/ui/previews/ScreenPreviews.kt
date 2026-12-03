package com.example.ui.previews

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.example.domain.CannonOriginVariant
import com.example.domain.Coordinates
import com.example.domain.FireMode
import com.example.domain.FiringHistoryEntry
import com.example.domain.OscCalculatorEngine
import com.example.ui.FireControlUiState
import com.example.ui.ScreenMode
import com.example.ui.components.AmoledRedAtmosphereBackground
import com.example.ui.haptics.HapticFeedbackManager
import com.example.ui.haptics.LocalHapticManager
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InputScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.LocalPopupMetrics
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PopupLayoutMetrics

@Composable
private fun PreviewOscShell(
    reducedMotion: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val hapticManager = remember(context) { HapticFeedbackManager(context) }

    MyApplicationTheme {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(AmoledBlack)
        ) {
            val metrics = remember(maxWidth, maxHeight) {
                PopupLayoutMetrics(maxWidth = maxWidth, maxHeight = maxHeight)
            }
            CompositionLocalProvider(
                LocalHapticManager provides hapticManager,
                LocalPopupMetrics provides metrics,
                LocalReducedMotion provides reducedMotion
            ) {
                AmoledRedAtmosphereBackground(scrollProgress = 0f)
                content()
            }
        }
    }
}

private fun previewSampleResult() = OscCalculatorEngine.calculate(
    origin = Coordinates(16.0, 64.0, 0.0),
    targetCoords = Coordinates(1024.0, 68.0, -2048.0),
    fireMode = FireMode.NUKE,
    nukeSize = 10,
    stabDepth = 10,
    magazineSlot = 0,
    passcode = 940,
    cannonOrigin = CannonOriginVariant.OSC_MK6
)

private fun previewSampleHistory(): List<FiringHistoryEntry> {
    val result = previewSampleResult()
    return listOf(
        FiringHistoryEntry(
            id = 1710000000000L,
            cannonVariant = CannonOriginVariant.OSC_MK6,
            fireMode = FireMode.NUKE,
            originX = 16.0,
            originY = 64.0,
            originZ = 0.0,
            targetX = 1024.0,
            targetY = 68.0,
            targetZ = -2048.0,
            passcode = 940,
            nukeSize = 10,
            stabDepth = 10,
            magazineSlot = 0,
            distance = result.distance,
            azimuthDegrees = result.azimuthDegrees,
            totalTnt = result.tntRequirements.totalTnt,
            timeEstimate = result.timeEstimate
        ),
        FiringHistoryEntry(
            id = 1709999000000L,
            cannonVariant = CannonOriginVariant.OSC_SFC,
            fireMode = FireMode.NUKE,
            originX = 0.0,
            originY = 64.0,
            originZ = 0.0,
            targetX = -512.0,
            targetY = 70.0,
            targetZ = 1536.0,
            passcode = 940,
            nukeSize = 64,
            stabDepth = 10,
            magazineSlot = 0,
            distance = 1619.1,
            azimuthDegrees = 198.4,
            totalTnt = 420,
            timeEstimate = "18.4s"
        )
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Preview(name = "Input Console (MK6)", showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 915)
@Composable
fun InputScreenPreview() {
    val sampleHistory = remember { previewSampleHistory() }
    val state = remember(sampleHistory) {
        FireControlUiState(
            screenMode = ScreenMode.INPUT,
            cannonVariant = CannonOriginVariant.OSC_MK6,
            originXStr = "16",
            originYStr = "64",
            originZStr = "0",
            targetXStr = "1024",
            targetYStr = "68",
            targetZStr = "-2048",
            history = sampleHistory
        )
    }
    PreviewOscShell {
        InputScreen(
            state = state,
            onSelectField = {},
            onSetCannonVariant = {},
            onSetFireMode = {},
            onSetOriginPreset = {},
            onOpenPasscodeDrawer = {},
            onDismissPasscodeDrawer = {},
            onSetPasscode = {},
            onSetNukeSize = {},
            onCalculate = {},
            onOpenHistory = {},
            onApplyHistoryEntry = {}
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Preview(name = "Input Popup (270x360)", showBackground = true, backgroundColor = 0xFF000000, widthDp = 270, heightDp = 360)
@Composable
fun InputScreenPopupPreview() {
    val state = remember {
        FireControlUiState(
            screenMode = ScreenMode.INPUT,
            cannonVariant = CannonOriginVariant.OSC_MS,
            originXStr = "16"
        )
    }
    PreviewOscShell {
        Box(modifier = Modifier.fillMaxSize()) {
            InputScreen(
                state = state,
                onSelectField = {},
                onSetCannonVariant = {},
                onSetFireMode = {},
                onSetOriginPreset = {},
                onOpenPasscodeDrawer = {},
                onDismissPasscodeDrawer = {},
                onSetPasscode = {},
                onSetNukeSize = {},
                onCalculate = {},
                onOpenHistory = {},
                onApplyHistoryEntry = {}
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Preview(name = "Results Console", showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 915)
@Composable
fun ResultsScreenPreview() {
    val sampleResult = remember { previewSampleResult() }
    val state = remember(sampleResult) {
        FireControlUiState(
            screenMode = ScreenMode.RESULTS,
            cannonVariant = CannonOriginVariant.OSC_MK6,
            originXStr = "16",
            calculationResult = sampleResult
        )
    }
    PreviewOscShell {
        ResultsScreen(
            state = state,
            onBack = {},
            onOpenHistory = {}
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Preview(name = "History Log", showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 915)
@Composable
fun HistoryScreenPreview() {
    val sampleHistory = remember { previewSampleHistory() }
    PreviewOscShell {
        HistoryScreen(
            history = sampleHistory,
            onSelectEntry = {},
            onClearHistory = {},
            onBack = {}
        )
    }
}
