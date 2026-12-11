package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FireControlViewModel
import com.example.ui.HapticEvent
import com.example.ui.ScreenMode
import com.example.ui.components.AmoledRedAtmosphereBackground
import com.example.ui.components.CustomKeypad
import com.example.ui.components.LocalPrismBackdropState
import com.example.ui.components.PasscodePickerBottomSheet
import com.example.ui.components.PrismBackdropState
import com.example.ui.haptics.LocalHapticManager
import com.example.ui.haptics.rememberHapticFeedbackManager
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InputScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.LocalPopupMetrics
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.OscMotion
import com.example.ui.theme.PopupLayoutMetrics
import kotlinx.coroutines.delay
import kotlin.math.PI

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            MyApplicationTheme {
                FireControlApp()
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FireControlApp(
    viewModel: FireControlViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hapticManager = rememberHapticFeedbackManager()
    val reducedMotion = remember(hapticManager) { hapticManager.isReducedMotionEnabled() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Enforce strict mutual exclusion between system keyboard / focus and Passcode Drawer / Custom Keypad
    LaunchedEffect(state.isPasscodeDrawerOpen) {
        if (state.isPasscodeDrawerOpen) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    LaunchedEffect(state.activeField) {
        if (state.activeField != null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    // Coordinated visual panel presentation prevents overlap or flicker when switching between Drawer and Keypad
    val wantDrawer = state.isPasscodeDrawerOpen && state.screenMode == ScreenMode.INPUT
    val wantKeypad = state.activeField != null && !wantDrawer && state.screenMode == ScreenMode.INPUT
    var showDrawerVisual by remember { mutableStateOf(wantDrawer) }
    var showKeypadVisual by remember { mutableStateOf(wantKeypad) }

    LaunchedEffect(wantDrawer, wantKeypad, reducedMotion) {
        when {
            wantDrawer -> {
                val keypadWasOpen = showKeypadVisual
                showKeypadVisual = false
                if (keypadWasOpen && !reducedMotion) {
                    delay(125L)
                }
                showDrawerVisual = true
            }
            wantKeypad -> {
                val drawerWasOpen = showDrawerVisual
                showDrawerVisual = false
                if (drawerWasOpen && !reducedMotion) {
                    delay(130L)
                }
                showKeypadVisual = true
            }
            else -> {
                showDrawerVisual = false
                showKeypadVisual = false
            }
        }
    }

    // Non-state anchor tracker avoids root recompositions during scroll/layout; snapshots taken on open
    val anchorTracker = remember { AnchorGeometryTracker() }
    var snappedPasscodeAnchor by remember { mutableStateOf<Rect?>(null) }
    var snappedFieldAnchorXFraction by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(wantDrawer) {
        if (wantDrawer) {
            snappedPasscodeAnchor = anchorTracker.passcodeBoundsInRoot
        }
    }
    LaunchedEffect(state.activeField) {
        if (state.activeField != null) {
            snappedFieldAnchorXFraction = anchorTracker.activeFieldCenterXFraction
        }
    }

    // Back priority: Passcode Drawer -> Custom Keypad -> Screen BackHandlers
    BackHandler(enabled = state.isPasscodeDrawerOpen) {
        viewModel.dismissPasscodeDrawer()
    }
    BackHandler(enabled = !state.isPasscodeDrawerOpen && state.activeField != null) {
        viewModel.dismissKeypad()
    }

    LaunchedEffect(viewModel, hapticManager) {
        viewModel.hapticEvents.collect { event ->
            when (event) {
                HapticEvent.CALCULATION_SUCCESS -> hapticManager.performCalculationSuccess()
                HapticEvent.HISTORY_SELECTED -> hapticManager.performSelection()
            }
        }
    }

    // Preserve scroll positions seamlessly across INPUT <-> RESULTS <-> HISTORY navigation
    val inputScrollState: ScrollState = rememberScrollState()
    val resultsScrollState: ScrollState = rememberScrollState()
    val historyScrollState: ScrollState = rememberScrollState()

    // Reset results scroll to top only when a brand-new firing solution is calculated
    val resultKey = state.calculationResult
    LaunchedEffect(resultKey) {
        if (resultKey != null && resultsScrollState.value > 0) {
            resultsScrollState.scrollTo(0)
        }
    }

    val prismBackdropState = remember { PrismBackdropState() }
    val parallaxAnim = remember { Animatable(0f) }
    val currentScreenMode by rememberUpdatedState(state.screenMode)
    LaunchedEffect(reducedMotion) {
        snapshotFlow {
            prismBackdropState.targetParallaxForScreen(currentScreenMode.ordinal)
        }.collect { target ->
            parallaxAnim.animateTo(
                targetValue = target,
                animationSpec = if (reducedMotion) tween(90) else spring(stiffness = Spring.StiffnessLow)
            )
        }
    }

    val rootsPhaseState: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val rootsTransition = rememberInfiniteTransition(label = "GlobalPrismRootsAtmosphere")
        rootsTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat() * 12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 56000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "GlobalRootsTime"
        )
    }

    prismBackdropState.scrollParallaxState = parallaxAnim.asState()
    prismBackdropState.rootsPhaseState = rootsPhaseState

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .onSizeChanged {
                anchorTracker.rootWidthPx = it.width.toFloat()
                prismBackdropState.rootWidthPx = it.width.toFloat()
                prismBackdropState.rootHeightPx = it.height.toFloat()
            }
    ) {
        val popupMetrics = remember(maxWidth, maxHeight) {
            PopupLayoutMetrics(maxWidth = maxWidth, maxHeight = maxHeight)
        }

        CompositionLocalProvider(
            LocalHapticManager provides hapticManager,
            LocalPopupMetrics provides popupMetrics,
            LocalReducedMotion provides reducedMotion,
            LocalPrismBackdropState provides prismBackdropState
        ) {
            // Pure AMOLED Black (#000000) with GPU Red Atmosphere Roots
            AmoledRedAtmosphereBackground()

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing.union(WindowInsets.ime),
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // SharedTransitionLayout strictly scoped to screen viewport (never over CustomKeypad)
                    SharedTransitionLayout(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        val sharedScope = this@SharedTransitionLayout

                        Box(modifier = Modifier.fillMaxSize()) {
                            // Tap outside keypad to dismiss smoothly
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showKeypadVisual,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(130)),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            viewModel.dismissKeypad()
                                        }
                                )
                            }

                            // Shared-Element Screen Transformations across INPUT <-> RESULTS <-> HISTORY
                            AnimatedContent(
                                targetState = state.screenMode,
                                contentKey = { it },
                                transitionSpec = {
                                    val forward = targetState.ordinal > initialState.ordinal
                                    OscMotion.screenTransition(forward = forward, reducedMotion = reducedMotion)
                                },
                                label = "ScreenTransition"
                            ) { screen ->
                                when (screen) {
                                    ScreenMode.INPUT -> {
                                        InputScreen(
                                            state = state,
                                            onSelectField = { viewModel.selectField(it) },
                                            onSetCannonVariant = { viewModel.setCannonVariant(it) },
                                            onSetFireMode = { viewModel.setFireMode(it) },
                                            onSetOriginPreset = { viewModel.setOriginPreset(it) },
                                            onOpenPasscodeDrawer = { viewModel.openPasscodeDrawer() },
                                            onDismissPasscodeDrawer = { viewModel.dismissPasscodeDrawer() },
                                            onSetPasscode = { viewModel.setPasscode(it) },
                                            onSetNukeSize = { viewModel.setNukeSize(it) },
                                            onCalculate = { viewModel.calculateSolution() },
                                            onOpenHistory = { viewModel.openHistory() },
                                            onApplyHistoryEntry = { viewModel.applyHistoryEntry(it) },
                                            onRetryLoadHistory = { viewModel.retryLoadHistory() },
                                            scrollState = inputScrollState,
                                            renderPasscodeSheet = false,
                                            sharedScope = sharedScope,
                                            screenVisibilityScope = this@AnimatedContent,
                                            onPasscodeAnchorChanged = {
                                                anchorTracker.passcodeBoundsInRoot = it
                                            },
                                            onFieldAnchorChanged = { bounds ->
                                                val rw = anchorTracker.rootWidthPx
                                                if (rw > 0f) {
                                                    val fraction = (bounds.center.x / rw).coerceIn(0.12f, 0.88f)
                                                    anchorTracker.activeFieldCenterXFraction = fraction
                                                    snappedFieldAnchorXFraction = fraction
                                                }
                                            },
                                            onScrollProgressChanged = { prismBackdropState.updateScrollProgress(0, it) }
                                        )
                                    }
                                    ScreenMode.RESULTS -> {
                                        ResultsScreen(
                                            state = state,
                                            onBack = { viewModel.returnToInputs() },
                                            onOpenHistory = { viewModel.openHistory() },
                                            scrollState = resultsScrollState,
                                            sharedScope = sharedScope,
                                            screenVisibilityScope = this@AnimatedContent,
                                            onScrollProgressChanged = { prismBackdropState.updateScrollProgress(1, it) }
                                        )
                                    }
                                    ScreenMode.HISTORY -> {
                                        HistoryScreen(
                                            history = state.history,
                                            onSelectEntry = { viewModel.applyHistoryEntry(it) },
                                            onClearHistory = { viewModel.clearHistory() },
                                            onBack = { viewModel.returnToInputs() },
                                            historyState = state.historyState,
                                            onRetryLoad = { viewModel.retryLoadHistory() },
                                            scrollState = historyScrollState,
                                            sharedScope = sharedScope,
                                            screenVisibilityScope = this@AnimatedContent,
                                            onScrollProgressChanged = { prismBackdropState.updateScrollProgress(2, it) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Docked Optical Liquid Glass Keypad cleanly below unobstructed scroll viewport
                    CustomKeypad(
                        activeField = state.activeField,
                        currentValue = state.activeField?.let { state.getFieldValue(it) } ?: "",
                        onDigitPress = { viewModel.onDigitPress(it) },
                        onToggleSign = { viewModel.onToggleSign() },
                        onBackspace = { viewModel.onBackspace() },
                        onClear = { viewModel.onClear() },
                        onPreviousField = { viewModel.previousField() },
                        onNextField = { viewModel.nextField() },
                        onDismiss = { viewModel.dismissKeypad() },
                        isVisible = showKeypadVisual,
                        anchorCenterXFraction = snappedFieldAnchorXFraction,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }

            // Root-level Passcode Drawer aligns directly with root coordinates (no status-bar jump)
            PasscodePickerBottomSheet(
                isVisible = showDrawerVisual,
                currentPasscode = state.passcode,
                onSelectPasscode = { viewModel.setPasscode(it) },
                onDismiss = { viewModel.dismissPasscodeDrawer() },
                sourceBoundsInRoot = snappedPasscodeAnchor ?: anchorTracker.passcodeBoundsInRoot
            )
        }
    }
}

@Stable
private class AnchorGeometryTracker {
    var passcodeBoundsInRoot: Rect? = null
    var activeFieldCenterXFraction: Float? = null
    var rootWidthPx: Float = 0f
}
