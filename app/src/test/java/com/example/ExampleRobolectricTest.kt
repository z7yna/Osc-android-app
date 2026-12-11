package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.HistoryLoadResult
import com.example.data.MK6Memory
import com.example.data.MSMemory
import com.example.data.SFMemory
import com.example.domain.CannonOriginVariant
import com.example.domain.FireMode
import com.example.domain.SFC_PAYLOAD_SIZES
import com.example.ui.FireControlUiState
import com.example.ui.FireControlViewModel
import com.example.ui.HistoryListState
import com.example.ui.ScreenMode
import com.example.ui.components.ActiveField
import com.example.ui.components.GlassActionButton
import com.example.ui.components.LocalPrismBackdropState
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.HapticFeedbackManager
import com.example.ui.haptics.LocalHapticManager
import com.example.ui.haptics.LocalVisualHapticState
import com.example.ui.haptics.VisualHapticState
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.HighlightWhite
import com.example.ui.theme.LocalPopupMetrics
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PopupLayoutMetrics
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalSharedTransitionApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("osc_mk6_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("osc_ms_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("osc_sf_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("osc_selector_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
    }

    @Test
    fun `read string from context`() {
        val appName = app.getString(R.string.app_name)
        assertEquals("OSC Fire Control", appName)
    }

    @Test
    fun `startup launches MainActivity and renders initial UI without black screen`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        controller.pause().stop().destroy()

        val vm = FireControlViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }
        composeRule.onNodeWithText("CANNON ORIGIN").assertIsDisplayed()
        composeRule.onNodeWithTag("calculate_play_button").assertIsDisplayed()
    }

    @Test
    fun `startup recovers cleanly when saved state had RESULTS or corrupted preferences`() {
        // Case A: valid configuration saved on RESULTS screen restores calculationResult cleanly
        val mk6Prefs = app.getSharedPreferences("osc_mk6_prefs", Context.MODE_PRIVATE)
        mk6Prefs.edit()
            .putString("screen_mode", ScreenMode.RESULTS.name)
            .commit()

        val vmValid = FireControlViewModel(app)
        assertEquals(ScreenMode.RESULTS, vmValid.uiState.value.screenMode)
        assertNotNull(vmValid.uiState.value.calculationResult)

        // Case B: corrupted/type-mismatched preferences + invalid RESULTS falls back to INPUT
        mk6Prefs.edit().clear()
            .putString("origin_x", "CORRUPTED_STRING_NOT_FLOAT") // wrong type -> ClassCastException guard
            .putFloat("origin_y", Float.NaN) // non-finite float guard
            .putString("target_z", "CORRUPTED")
            .putString("passcode", "BAD_INT")
            .putString("screen_mode", ScreenMode.RESULTS.name)
            .putString("firing_history", "{broken_json!!")
            .putInt("origin_x_unused", 1)
            .commit()
        // Force invalid origin_x=5 while screen_mode=RESULTS so validate() fails
        mk6Prefs.edit().remove("origin_x").putFloat("origin_x", 5f).commit()

        val vmCorrupted = FireControlViewModel(app)
        assertEquals(ScreenMode.INPUT, vmCorrupted.uiState.value.screenMode)
        assertEquals(emptyList<Any>(), vmCorrupted.uiState.value.history)

        // Case C: ResultsScreen renders safe fallback UI if calculationResult is ever null
        composeRule.setContent {
            MyApplicationTheme {
                ResultsScreen(
                    state = FireControlUiState(screenMode = ScreenMode.RESULTS, calculationResult = null),
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("fallback_return_inputs_button").assertIsDisplayed()
    }

    @Test
    fun `mode memories MK6 MS SFC remain strictly isolated across switches restarts and resets`() {
        val vm1 = FireControlViewModel(app)

        // Mutate MK6
        vm1.setCannonVariant(CannonOriginVariant.OSC_MK6)
        vm1.selectField(ActiveField.TARGET_X)
        vm1.onClear()
        vm1.onDigitPress("1234")
        vm1.setFireMode(FireMode.STAB)
        vm1.setPasscode(999)
        vm1.calculateSolution()

        // Mutate MS
        vm1.setCannonVariant(CannonOriginVariant.OSC_MS)
        vm1.selectField(ActiveField.TARGET_X)
        vm1.onClear()
        vm1.onDigitPress("2500")
        vm1.setFireMode(FireMode.NUKE)
        vm1.setPasscode(555)

        // Mutate SFC
        vm1.setCannonVariant(CannonOriginVariant.OSC_SFC)
        vm1.selectField(ActiveField.TARGET_Z)
        vm1.onClear()
        vm1.onDigitPress("-900")
        vm1.setNukeSize(256)

        // Verify persisted stores directly
        val mk6Mem = MK6Memory(app)
        val msMem = MSMemory(app)
        val sfMem = SFMemory(app)
        assertEquals(1234.0, mk6Mem.targetX, 0.01)
        assertEquals(FireMode.STAB, mk6Mem.fireMode)
        assertEquals(999, mk6Mem.passcode)
        assertEquals(1, mk6Mem.getHistory().size)

        assertEquals(2500.0, msMem.targetX, 0.01)
        assertEquals(FireMode.NUKE, msMem.fireMode)
        assertEquals(555, msMem.passcode)
        assertEquals(0, msMem.getHistory().size)

        assertEquals(-900.0, sfMem.targetZ, 0.01)
        assertEquals(256, sfMem.nukeSize)

        // Reset MS only — MK6 and SFC must be untouched
        vm1.resetModeMemory(CannonOriginVariant.OSC_MS)
        val vm2 = FireControlViewModel(app) // simulate restart (last variant was SFC)
        assertEquals(CannonOriginVariant.OSC_SFC, vm2.uiState.value.cannonVariant)
        assertEquals("-900", vm2.uiState.value.targetZStr)
        assertEquals("256", vm2.uiState.value.nukeSizeStr)

        vm2.setCannonVariant(CannonOriginVariant.OSC_MS)
        assertEquals("1024", vm2.uiState.value.targetXStr)
        assertEquals("940", vm2.uiState.value.passcodeStr)

        vm2.setCannonVariant(CannonOriginVariant.OSC_MK6)
        assertEquals("1234", vm2.uiState.value.targetXStr)
        assertEquals(FireMode.STAB, vm2.uiState.value.fireMode)
        assertEquals("999", vm2.uiState.value.passcodeStr)
    }

    @Test
    fun `keyboard keypad and passcode drawer are mutually exclusive across all modes`() {
        val vm = FireControlViewModel(app)

        for (variant in CannonOriginVariant.entries) {
            vm.setCannonVariant(variant)
            vm.selectField(ActiveField.TARGET_X)
            assertEquals(ActiveField.TARGET_X, vm.uiState.value.activeField)
            assertFalse(vm.uiState.value.isPasscodeDrawerOpen)

            vm.openPasscodeDrawer()
            assertEquals(null, vm.uiState.value.activeField)
            assertTrue(vm.uiState.value.isPasscodeDrawerOpen)

            vm.selectField(ActiveField.TARGET_Z)
            assertEquals(ActiveField.TARGET_Z, vm.uiState.value.activeField)
            assertFalse(vm.uiState.value.isPasscodeDrawerOpen)
        }
    }

    @Test
    fun `visual haptics uses zero phone vibration and animates compression rebound pulse and reduced motion`() {
        // Verify VIBRATE permission is completely removed from AndroidManifest
        val pkgInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val requestedPerms = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse("Manifest must not request VIBRATE permission", requestedPerms.contains(Manifest.permission.VIBRATE))

        var nowMs = 1000L
        val manager = HapticFeedbackManager(app) { nowMs }
        assertFalse(manager.isReducedMotionEnabled())

        // Normal tap: 1 visual event, duplicate within dedupe window suppressed
        manager.performTap()
        manager.performTap()
        assertEquals(1, manager.tapCount)

        // Advance time beyond dedupe window
        nowMs += 100L
        manager.performTap()
        assertEquals(2, manager.tapCount)

        // Long press: fires once, repeated call while holding suppressed
        nowMs += 200L
        manager.performLongPress()
        nowMs += 50L
        manager.performLongPress()
        assertEquals(1, manager.longPressCount)

        // System reduced-motion scale check
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(manager.isReducedMotionEnabled())
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)

        // Compose UI test: touch-down compression, release spring rebound, single long-press pulse, drag-cancel = 0
        var simClock = 5000L
        val uiManager = HapticFeedbackManager(app) { simClock }
        var clickCount = 0
        var capturedVisualState: VisualHapticState? = null

        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticManager provides uiManager) {
                MyApplicationTheme {
                    GlassActionButton(
                        text = "TEST BTN",
                        onClick = { clickCount++ },
                        modifier = Modifier.testTag("test_haptic_btn"),
                        leadingIcon = {
                            capturedVisualState = LocalVisualHapticState.current
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = HighlightWhite,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }

        val state = capturedVisualState
        assertNotNull(state)
        assertEquals(1f, state!!.containerScale, 0.001f)
        assertEquals(1f, state.iconScale, 0.001f)

        // Touch down & hold briefly (under 92ms hold threshold) -> container compresses visually into surface
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("test_haptic_btn").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(80L)
        assertTrue("Button should report pressed visual state on touch-down", state.isPressedState)
        assertTrue("Container should compress smoothly on touch-down", state.containerScale < 0.99f)
        assertTrue("Container should press slightly down into surface", state.containerTranslationYDp > 0.1f)
        assertTrue("Icon should compress smoothly on touch-down", state.iconScale < 0.99f)

        // Release -> click triggers once, upward jump peaks negatively in Y + expands, then rebounds to rest
        composeRule.onNodeWithTag("test_haptic_btn").performTouchInput {
            up()
        }
        var minObservedY = 0f
        var maxObservedScale = 1f
        for (i in 0 until 20) {
            composeRule.mainClock.advanceTimeBy(16L)
            if (state.containerTranslationYDp < minObservedY) minObservedY = state.containerTranslationYDp
            if (state.containerScale > maxObservedScale) maxObservedScale = state.containerScale
        }
        assertTrue("Short tap should produce upward jump (minY=$minObservedY dp)", minObservedY < -0.5f)
        assertTrue("Upward jump should expand scale smoothly (maxScale=$maxObservedScale)", maxObservedScale > 1.005f)

        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(1, clickCount)
        assertEquals(1, uiManager.tapCount)
        assertEquals(0, uiManager.longPressCount)
        assertFalse(state.isPressedState)
        assertEquals(1f, state.containerScale, 0.01f)
        assertEquals(0f, state.containerTranslationYDp, 0.05f)
        assertEquals(1f, state.iconScale, 0.01f)

        // Long press -> ONE visual pulse + 1 LONG_PRESS telemetry, does NOT trigger onClick
        simClock += 1000L
        composeRule.onNodeWithTag("test_haptic_btn").performTouchInput {
            longClick()
        }
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        assertEquals(1, clickCount)
        assertEquals(1, uiManager.longPressCount)
        assertEquals(1, state.longPressPulseTrigger)
        assertEquals(HapticEventType.LONG_PRESS, uiManager.lastEvent)
        assertFalse(state.isPressedState)

        // Second distinct long press also works (gesture guard resets cleanly on release)
        simClock += 1000L
        composeRule.onNodeWithTag("test_haptic_btn").performTouchInput {
            longClick()
        }
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        assertEquals(2, uiManager.longPressCount)
        assertEquals(2, state.longPressPulseTrigger)

        // Cancelled gesture (move far outside bounds before lifting) -> 0 additional events & clean reset
        simClock += 1000L
        val totalBeforeCancel = uiManager.totalDispatchedCount
        composeRule.onNodeWithTag("test_haptic_btn").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, 600f))
            cancel()
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertEquals(totalBeforeCancel, uiManager.totalDispatchedCount)
        assertFalse(state.isPressedState)
    }

    @Test
    fun `popup floating window compact dimensions render all screens keypad drawer and radar safely`() {
        val vm = FireControlViewModel(app)

        composeRule.setContent {
            val metrics = PopupLayoutMetrics(maxWidth = 270.dp, maxHeight = 360.dp)
            val context = LocalContext.current
            val haptic = HapticFeedbackManager(context)
            CompositionLocalProvider(
                LocalPopupMetrics provides metrics,
                LocalHapticManager provides haptic
            ) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .size(width = 270.dp, height = 360.dp)
                            .background(AmoledBlack)
                    ) {
                        FireControlApp(viewModel = vm)
                    }
                }
            }
        }

        // Input screen visible in compact floating window
        composeRule.onNodeWithText("CANNON ORIGIN").assertIsDisplayed()
        composeRule.onNodeWithTag("calculate_play_button").assertIsDisplayed()

        // Open keypad -> mutual exclusion & keypad renders in compact window
        composeRule.onNodeWithTag("origin_x_well").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("keypad_done").assertIsDisplayed()

        // Open Passcode drawer -> closes keypad and renders adaptive grid
        composeRule.onNodeWithTag("passcode_well").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(null, vm.uiState.value.activeField)
        assertTrue(vm.uiState.value.isPasscodeDrawerOpen)
        composeRule.onNodeWithTag("passcode_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("close_passcode_drawer").performClick()
        composeRule.waitForIdle()

        // Scroll back to header and calculate firing solution -> switches to ResultsScreen
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.RESULTS, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("back_to_inputs_button").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_solution_button").assertIsDisplayed()
        // Verify Binary Punch Card appears first above Radar using unclipped positionInRoot.y
        composeRule.onNodeWithTag("binary_punch_card_panel").assertIsDisplayed()
        val popupPunchTop = composeRule.onNodeWithTag("binary_punch_card_panel").fetchSemanticsNode().positionInRoot.y
        val popupRadarTop = composeRule.onNodeWithTag("radar_alignment_panel").fetchSemanticsNode().positionInRoot.y
        assertTrue(
            "Binary Punch Card ($popupPunchTop) must appear above Radar ($popupRadarTop) in Pop-up Results",
            popupPunchTop < popupRadarTop && popupRadarTop > popupPunchTop + 100f
        )
        composeRule.onNodeWithTag("radar_alignment_panel").performScrollTo().assertIsDisplayed()

        // Navigate back to Inputs, then open HistoryScreen in compact popup window
        composeRule.onNodeWithTag("back_to_inputs_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.INPUT, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("history_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.HISTORY, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("history_view").assertIsDisplayed()
        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed()
    }

    @Test
    fun `smooth mode transitions keypad drawer handoff and history empty crossfade work without overlap`() {
        val vm = FireControlViewModel(app)

        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }

        // Default MK6 shows Nuke/Stab + Payload + Magazine
        composeRule.onNodeWithTag("magazine_well").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("fire_mode_stab").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payload_well").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("STAB DEPTH").assertIsDisplayed()

        // Switch to SFC -> crossfades to PAYLOAD SIZE (BLOCKS) and hides magazine & passcode
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sfc_size_256").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("magazine_well").assertDoesNotExist()
        composeRule.onNodeWithTag("passcode_well").assertDoesNotExist()

        // Switch to MS -> crossfades back to NUKE/STAB + passcode without magazine
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("passcode_well").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("magazine_well").assertDoesNotExist()

        // Switch back to MK6 -> restores isolated STAB mode and magazine well
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("magazine_well").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("STAB DEPTH").assertIsDisplayed()

        // Coordinated Keypad <-> Passcode Drawer handoff (never overlapping)
        composeRule.onNodeWithTag("origin_x_well").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("keypad_done").assertIsDisplayed()
        composeRule.onNodeWithTag("passcode_drawer").assertDoesNotExist()

        composeRule.onNodeWithTag("passcode_well").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("passcode_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("keypad_done").assertDoesNotExist()

        // Selecting passcode dismisses drawer cleanly
        composeRule.onNodeWithTag("close_passcode_drawer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("passcode_drawer").assertDoesNotExist()

        // Calculate -> Results -> Back -> History -> Clear -> Empty State Crossfade
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.RESULTS, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("copy_solution_button").assertIsDisplayed()

        composeRule.onNodeWithTag("back_to_inputs_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.INPUT, vm.uiState.value.screenMode)

        composeRule.onNodeWithTag("history_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed()

        composeRule.onNodeWithTag("history_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("NO FIRING SOLUTIONS STORED").assertIsDisplayed()
    }

    @Test
    fun `reduced motion scale disables decorative loops and navigates cleanly`() {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val vm = FireControlViewModel(app)

        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }

        composeRule.onNodeWithTag("calculate_play_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.RESULTS, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("back_to_inputs_button").assertIsDisplayed()

        composeRule.onNodeWithTag("back_to_inputs_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.INPUT, vm.uiState.value.screenMode)
    }

    @Test
    fun `global shared element transitions across INPUT RESULTS HISTORY MK6 MS SF and anchored drawer`() {
        val vm = FireControlViewModel(app)

        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }

        // 1. INPUT -> RESULTS via Play orb
        composeRule.onNodeWithTag("calculate_play_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.RESULTS, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("copy_solution_button").assertIsDisplayed()
        composeRule.onNodeWithTag("back_to_inputs_button").assertIsDisplayed()
        composeRule.onNodeWithTag("results_history_button").assertIsDisplayed()

        // 2. Direct RESULTS -> HISTORY via shared top-bar History button
        composeRule.onNodeWithTag("results_history_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.HISTORY, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("history_view").assertIsDisplayed()
        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed()
        composeRule.onNodeWithTag("history_clear_button").assertIsDisplayed()

        // 3. HISTORY -> INPUT via shared INPUTS back pill
        composeRule.onNodeWithTag("history_back_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.INPUT, vm.uiState.value.screenMode)
        composeRule.onNodeWithText("CANNON ORIGIN").assertIsDisplayed()

        // 4. Mode switches MK6 -> MS -> SFC -> MK6 animate cleanly & preserve isolated values
        vm.selectField(ActiveField.TARGET_X)
        vm.onClear()
        vm.onDigitPress("1400")
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(CannonOriginVariant.OSC_MS, vm.uiState.value.cannonVariant)
        assertEquals("1024", vm.uiState.value.targetXStr)

        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(CannonOriginVariant.OSC_SFC, vm.uiState.value.cannonVariant)
        composeRule.onNodeWithTag("sfc_size_256").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("1400", vm.uiState.value.targetXStr)

        // 5. Open & close anchored Password Drawer (plus mid-flight interruption)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("passcode_well").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(64L)
        composeRule.onNodeWithTag("passcode_drawer").assertIsDisplayed()
        // Dismiss mid-flight and reopen cleanly
        vm.dismissPasscodeDrawer()
        composeRule.mainClock.advanceTimeBy(48L)
        vm.openPasscodeDrawer()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("passcode_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("close_passcode_drawer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("passcode_drawer").assertDoesNotExist()
    }

    @Test
    fun `rapid repeated back and forth navigation leaves single settled screen without exceptions`() {
        val vm = FireControlViewModel(app)

        composeRule.setContent {
            val metrics = PopupLayoutMetrics(maxWidth = 270.dp, maxHeight = 360.dp)
            CompositionLocalProvider(LocalPopupMetrics provides metrics) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .size(width = 270.dp, height = 360.dp)
                            .background(AmoledBlack)
                    ) {
                        FireControlApp(viewModel = vm)
                    }
                }
            }
        }

        // Advance clock manually mid-transition to stress interruptible SharedTransitionLayout + mode switches
        composeRule.mainClock.autoAdvance = false
        vm.calculateSolution()
        composeRule.mainClock.advanceTimeBy(60L)
        vm.openHistory()
        composeRule.mainClock.advanceTimeBy(60L)
        vm.returnToInputs()
        composeRule.mainClock.advanceTimeBy(50L)
        vm.setCannonVariant(CannonOriginVariant.OSC_MS)
        composeRule.mainClock.advanceTimeBy(40L)
        vm.setCannonVariant(CannonOriginVariant.OSC_SFC)
        composeRule.mainClock.advanceTimeBy(40L)
        vm.setCannonVariant(CannonOriginVariant.OSC_MK6)
        composeRule.mainClock.advanceTimeBy(40L)
        vm.calculateSolution()
        composeRule.mainClock.advanceTimeBy(50L)
        vm.openHistory()
        composeRule.mainClock.advanceTimeBy(50L)
        vm.returnToInputs()

        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        assertEquals(ScreenMode.INPUT, vm.uiState.value.screenMode)
        assertEquals(CannonOriginVariant.OSC_MK6, vm.uiState.value.cannonVariant)
        // Unique single settled Input screen (assertIsDisplayed fails if >1 node matches)
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("back_to_inputs_button").assertDoesNotExist()
        composeRule.onNodeWithTag("history_view").assertDoesNotExist()
    }

    @Test
    fun `frame by frame full user journey renders without crash or layout freeze`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        controller.pause().stop().destroy()

        val vm = FireControlViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }

        fun stepFrames(frames: Int = 20, stepMs: Long = 32L) {
            for (i in 0 until frames) {
                composeRule.mainClock.advanceTimeBy(stepMs)
                composeRule.waitForIdle()
            }
        }

        fun SemanticsNodeInteraction.assertHasNonZeroBounds(label: String): SemanticsNodeInteraction {
            val bounds = fetchSemanticsNode(label).boundsInRoot
            assertTrue("$label width must be > 0 (was ${bounds.width})", bounds.width > 0f)
            assertTrue("$label height must be > 0 (was ${bounds.height})", bounds.height > 0f)
            return this
        }

        composeRule.mainClock.autoAdvance = false
        stepFrames(8)
        composeRule.onNodeWithTag("origin_x_well").performScrollTo().assertIsDisplayed().assertHasNonZeroBounds("origin_x_well")

        // Tap Origin X well -> keypad opens frame-by-frame
        composeRule.onNodeWithTag("origin_x_well").performScrollTo().performClick()
        stepFrames(18)
        composeRule.onNodeWithTag("keypad_done").assertIsDisplayed().assertHasNonZeroBounds("keypad_done")
        composeRule.onNodeWithTag("keypad_1").performClick()
        composeRule.onNodeWithTag("keypad_6").performClick()
        stepFrames(4)
        composeRule.onNodeWithTag("keypad_done").performClick()
        stepFrames(18)

        // Tap passcode well -> drawer opens frame-by-frame -> close
        composeRule.onNodeWithTag("passcode_well").performScrollTo().performClick()
        stepFrames(18)
        composeRule.onNodeWithTag("passcode_drawer").assertIsDisplayed().assertHasNonZeroBounds("passcode_drawer")
        composeRule.onNodeWithTag("close_passcode_drawer").performClick()
        stepFrames(18)

        // Switch modes frame-by-frame: MK6 -> MS -> SFC -> MK6
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").performScrollTo().performClick()
        stepFrames(20)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").assertIsDisplayed().assertHasNonZeroBounds("variant_ms")
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").performScrollTo().performClick()
        stepFrames(20)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").assertIsDisplayed().assertHasNonZeroBounds("variant_sfc")
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").performScrollTo().performClick()
        stepFrames(20)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").assertIsDisplayed().assertHasNonZeroBounds("variant_mk6")

        // Calculate -> Results -> History -> Clear -> Inputs frame-by-frame
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().assertHasNonZeroBounds("calculate_play_button").performClick()
        stepFrames(20)
        composeRule.onNodeWithTag("copy_solution_button").assertIsDisplayed().assertHasNonZeroBounds("copy_solution_button")
        composeRule.onNodeWithTag("results_history_button").performClick()
        stepFrames(20)
        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed().assertHasNonZeroBounds("history_entry_0")
        composeRule.onNodeWithTag("history_clear_button").performClick()
        stepFrames(20)
        composeRule.onNodeWithText("NO FIRING SOLUTIONS STORED").assertIsDisplayed().assertHasNonZeroBounds("empty_history")
        composeRule.onNodeWithTag("history_back_button").performClick()
        stepFrames(20)
        composeRule.onNodeWithTag("calculate_play_button").assertIsDisplayed().assertHasNonZeroBounds("calculate_play_button_return")
    }

    @Test
    fun `copy confirmation morph and multi-entry history clear transition cleanly`() {
        val vm = FireControlViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }

        // Log two solutions so History has both HERO_CARD (#0) and SECONDARY_CARD (#1)
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Verify Copy button transitions smoothly to COPIED state
        composeRule.onNodeWithTag("copy_solution_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("COPIED").assertIsDisplayed()

        // Return, calculate second solution, open History, clear all entries
        composeRule.onNodeWithTag("back_to_inputs_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("results_history_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed()
        composeRule.onNodeWithTag("history_entry_1").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("history_clear_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("NO FIRING SOLUTIONS STORED").assertIsDisplayed()
        composeRule.onNodeWithTag("history_entry_1").assertDoesNotExist()
    }

    @Test
    fun `results screen enforces exact section order 1 to 4 and redesigned binary punch card across modes`() {
        val vm = FireControlViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }

        // MK6: 1. Binary Punch Card -> 2. Mission Timing -> 3. Mechanical Adjustment -> 4. TNT Munitions -> Radar -> Telemetry
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.RESULTS, vm.uiState.value.screenMode)

        // Measure all vertical positions at the same scroll offset before scrolling sections into view
        val punchY = composeRule.onNodeWithTag("binary_punch_card_panel").assertIsDisplayed().fetchSemanticsNode().positionInRoot.y
        val timingY = composeRule.onNodeWithTag("mission_timing_panel").fetchSemanticsNode().positionInRoot.y
        val mechY = composeRule.onNodeWithTag("mechanical_adjustments_panel").fetchSemanticsNode().positionInRoot.y
        val tntY = composeRule.onNodeWithTag("tnt_munitions_panel").fetchSemanticsNode().positionInRoot.y
        val radarY = composeRule.onNodeWithTag("radar_alignment_panel").fetchSemanticsNode().positionInRoot.y
        val telemetryY = composeRule.onNodeWithTag("telemetry_panel").fetchSemanticsNode().positionInRoot.y

        assertTrue("1. Binary Punch Card ($punchY) must be above 2. Mission Timing ($timingY)", punchY < timingY)
        assertTrue("2. Mission Timing ($timingY) must be above 3. Mechanical Adjustments ($mechY)", timingY < mechY)
        assertTrue("3. Mechanical Adjustments ($mechY) must be above 4. TNT Munitions ($tntY)", mechY < tntY)
        assertTrue("4. TNT Munitions ($tntY) must be above Radar ($radarY)", tntY < radarY)
        assertTrue("Radar ($radarY) must be above Telemetry ($telemetryY)", radarY < telemetryY)

        composeRule.onNodeWithTag("mission_timing_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mechanical_adjustments_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tnt_munitions_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("radar_alignment_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_panel").performScrollTo().assertIsDisplayed()

        // Verify restored clean MK6 Binary Punch Card (no cluttered table headers/footers)
        composeRule.onNodeWithTag("binary_punch_card_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("BINARY PUNCH CARD (5×13)").assertIsDisplayed()
        composeRule.onNodeWithText("READY").assertIsDisplayed()
        composeRule.onNodeWithText("CZ").assertDoesNotExist()
        composeRule.onNodeWithText("NODES ").assertDoesNotExist()

        // SFC mode: 1. Dual-Channel Terminal -> 2. Mission Timing -> 4. TNT Munitions -> Radar
        composeRule.onNodeWithTag("back_to_inputs_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val sfcPunchY = composeRule.onNodeWithTag("binary_punch_card_panel").assertIsDisplayed().fetchSemanticsNode().positionInRoot.y
        val sfcTimingY = composeRule.onNodeWithTag("mission_timing_panel").fetchSemanticsNode().positionInRoot.y
        composeRule.onNodeWithTag("mechanical_adjustments_panel").assertDoesNotExist()
        val sfcTntY = composeRule.onNodeWithTag("tnt_munitions_panel").fetchSemanticsNode().positionInRoot.y
        val sfcRadarY = composeRule.onNodeWithTag("radar_alignment_panel").fetchSemanticsNode().positionInRoot.y

        assertTrue("SFC Dual-Channel Terminal ($sfcPunchY) must appear above Mission Timing ($sfcTimingY)", sfcPunchY < sfcTimingY)
        assertTrue("SFC Mission Timing ($sfcTimingY) must appear above TNT Munitions ($sfcTntY)", sfcTimingY < sfcTntY)
        assertTrue("SFC TNT Munitions ($sfcTntY) must appear above Radar ($sfcRadarY)", sfcTntY < sfcRadarY)

        composeRule.onNodeWithText("ORANGE:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("BLUE:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("mission_timing_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tnt_munitions_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("radar_alignment_panel").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `unified button geometry segmented controls circular selectors and red roots remain intact in normal and popup modes`() {
        val vm = FireControlViewModel(app)

        composeRule.setContent {
            Box(modifier = Modifier.size(width = 270.dp, height = 360.dp)) {
                MyApplicationTheme {
                    FireControlApp(viewModel = vm)
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Segmented mode tabs sit cleanly on the same horizontal row without overlapping
        val mk6Bounds = composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").fetchSemanticsNode().boundsInRoot
        val msBounds = composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").fetchSemanticsNode().boundsInRoot
        val sfcBounds = composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").fetchSemanticsNode().boundsInRoot
        assertTrue("MK6/MS/SFC height must match closely", abs(mk6Bounds.height - msBounds.height) < 2f && abs(msBounds.height - sfcBounds.height) < 2f)
        assertTrue("Segmented tabs must not overlap horizontally", mk6Bounds.right <= msBounds.left + 1f && msBounds.right <= sfcBounds.left + 1f)

        // 2. Header circular History + Play buttons must not overlap or clip in 270dp width
        val historyBounds = composeRule.onNodeWithTag("history_button").fetchSemanticsNode().boundsInRoot
        val playBounds = composeRule.onNodeWithTag("calculate_play_button").fetchSemanticsNode().boundsInRoot
        assertTrue("History button must be strictly left of Play button", historyBounds.right <= playBounds.left + 2f)
        assertTrue("Play button must stay within 270dp bounds", playBounds.right > 0f && playBounds.width > 0f)

        // 3. Fire Mode compact segmented toggle works cleanly
        composeRule.onNodeWithTag("fire_mode_stab").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(FireMode.STAB, vm.uiState.value.fireMode)
        composeRule.onNodeWithTag("fire_mode_nuke").performClick()
        composeRule.waitForIdle()
        assertEquals(FireMode.NUKE, vm.uiState.value.fireMode)

        // 4. Switch to OSC SFC -> verify circular payload selection buttons (16..1024) are round & selectable
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        SFC_PAYLOAD_SIZES.forEach { size ->
            val node = composeRule.onNodeWithTag("sfc_size_$size").performScrollTo()
            node.assertIsDisplayed()
            val b = node.fetchSemanticsNode().boundsInRoot
            assertTrue("SFC circular selector $size must have equal width & height", abs(b.width - b.height) < 2f)
        }
        composeRule.onNodeWithTag("sfc_size_1024").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1024, vm.uiState.value.nukeSize)
    }

    @Test
    fun `red roots background animation phase advances continuously across frames`() {
        val backdrop = com.example.ui.components.PrismBackdropState()
        var rootCompositions = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "TestRootsPhase")
            val phaseState = infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = (2f * kotlin.math.PI).toFloat() * 12f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    animation = androidx.compose.animation.core.tween(56000, easing = androidx.compose.animation.core.LinearEasing),
                    repeatMode = androidx.compose.animation.core.RepeatMode.Restart
                ),
                label = "TestRootsPhaseVal"
            )
            backdrop.rootsPhaseState = phaseState
            CompositionLocalProvider(LocalPrismBackdropState provides backdrop) {
                MyApplicationTheme {
                    Box(modifier = Modifier.size(390.dp, 844.dp)) {
                        androidx.compose.runtime.SideEffect { rootCompositions++ }
                        com.example.ui.components.AmoledRedAtmosphereBackground()
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val compsAfterSetup = rootCompositions
        val phaseT0 = backdrop.currentRootsPhase
        repeat(15) {
            composeRule.mainClock.advanceTimeBy(100L)
            composeRule.waitForIdle()
        }
        val phaseT1 = backdrop.currentRootsPhase
        assertTrue("Red roots continuous phase must advance over time ($phaseT0 -> $phaseT1)", phaseT1 > phaseT0 + 0.05f)
        assertEquals("Continuous red roots motion must cause zero Compose recompositions", compsAfterSetup, rootCompositions)
    }

    @Test
    fun `rapid repeated calculations and duplicate stored history ids never crash with duplicate keys`() {
        val prefs = app.getSharedPreferences("osc_mk6_prefs", Context.MODE_PRIVATE)
        val duplicateJson = """
            [
              {"id": 1000, "cannonVariant": "OSC_MK6", "fireMode": "nuke", "targetName": "A", "originX": 0.0, "originY": 64.0, "originZ": 0.0, "targetX": 512.0, "targetY": 64.0, "targetZ": 512.0, "passcode": 940, "nukeSize": 10, "stabDepth": 30, "magazineSlot": 1, "totalTnt": 100, "distance": 724.0, "azimuthDegrees": 45.0, "timeEstimate": "10s"},
              {"id": 1000, "cannonVariant": "OSC_MK6", "fireMode": "nuke", "targetName": "B", "originX": 0.0, "originY": 64.0, "originZ": 0.0, "targetX": 1024.0, "targetY": 64.0, "targetZ": 1024.0, "passcode": 940, "nukeSize": 10, "stabDepth": 30, "magazineSlot": 2, "totalTnt": 200, "distance": 1448.0, "azimuthDegrees": 45.0, "timeEstimate": "12s"}
            ]
        """.trimIndent()
        prefs.edit().putString("firing_history", duplicateJson).commit()

        val mk6Mem = MK6Memory(app)
        val loadResult = mk6Mem.loadHistoryResult()
        assertTrue(loadResult is HistoryLoadResult.Success)
        val loaded = (loadResult as HistoryLoadResult.Success).entries
        assertEquals("Duplicate IDs in storage must deduplicate to 1 row", 1, loaded.size)
        assertEquals(1, loaded.distinctBy { it.id }.size)

        val vm = FireControlViewModel(app)
        repeat(4) {
            vm.calculateSolution()
        }
        val historyIds = vm.uiState.value.history.map { it.id }
        assertEquals("Every history entry id must remain strictly unique", historyIds.size, historyIds.distinct().size)

        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("results_history_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed()
        composeRule.onNodeWithTag("history_entry_1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `extreme keypad input decimal snap16 and overflow validation never crash`() {
        val vm = FireControlViewModel(app)
        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Enter decimal negative coordinate and snap to multiple of 16 via keypad_snap16
        composeRule.onNodeWithTag("origin_x_well").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("keypad_1").performClick()
        composeRule.onNodeWithTag("keypad_5").performClick()
        composeRule.onNodeWithTag("keypad_dot").performClick()
        composeRule.onNodeWithTag("keypad_5").performClick()
        composeRule.onNodeWithTag("keypad_sign").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("keypad_snap16").performClick()
        composeRule.waitForIdle()
        assertEquals("-16", vm.uiState.value.originXStr)
        assertTrue(vm.uiState.value.validationResult.isValid)

        // Repeatedly append digits -> safely capped without Int overflow crash
        repeat(15) {
            vm.onDigitPress("9")
        }
        assertTrue(vm.uiState.value.originXStr.count { it.isDigit() } <= 8)
        composeRule.onNodeWithTag("keypad_done").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `tiny compact popup window renders passcode drawer and keypad without coerceIn crash`() {
        val vm = FireControlViewModel(app)
        composeRule.setContent {
            Box(modifier = Modifier.size(width = 220.dp, height = 110.dp)) {
                MyApplicationTheme {
                    FireControlApp(viewModel = vm)
                }
            }
        }
        composeRule.waitForIdle()

        vm.openPasscodeDrawer()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("passcode_drawer").assertExists()
        vm.dismissPasscodeDrawer()
        composeRule.waitForIdle()

        vm.selectField(ActiveField.TARGET_X)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("keypad_done").assertExists()
    }

    @Test
    fun `history list surfaces real error state on corrupted json and recovers via retry or reset`() {
        val prefs = app.getSharedPreferences("osc_mk6_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("firing_history", "{corrupt_not_an_array").commit()

        val vm = FireControlViewModel(app)
        assertTrue(
            "Corrupted history JSON must produce Error state instead of silent empty or fake data",
            vm.uiState.value.historyState is HistoryListState.Error
        )

        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Input screen RecentHistoryStripCard shows Retry pill on error
        composeRule.onNodeWithTag("recent_history_retry_pill").performScrollTo().assertIsDisplayed()

        // History screen shows Error card with Retry and Reset Log controls
        composeRule.onNodeWithTag("history_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_error_card").assertIsDisplayed()

        // Fix underlying storage and tap Retry -> transitions cleanly to Ready
        val validJson = """
            [
              {"id": 2001, "cannonVariant": "osc_mk6", "fireMode": "nuke", "originX": 0.0, "originY": 64.0, "originZ": 0.0, "targetX": 1024.0, "targetY": 68.0, "targetZ": -2048.0, "passcode": 940, "nukeSize": 10, "stabDepth": 10, "magazineSlot": 0, "distance": 2289.7, "azimuthDegrees": 153.4, "totalTnt": 55, "timeEstimate": "12s"}
            ]
        """.trimIndent()
        prefs.edit().putString("firing_history", validJson).commit()
        composeRule.onNodeWithTag("history_retry_button").performClick()
        composeRule.waitForIdle()

        assertTrue(vm.uiState.value.historyState is HistoryListState.Ready)
        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed()

        // Corrupt again and test Reset Log recovery -> cleanly resets to Empty
        prefs.edit().putString("firing_history", "[123, 456]").commit()
        vm.retryLoadHistory()
        composeRule.waitForIdle()
        assertTrue(vm.uiState.value.historyState is HistoryListState.Error)
        composeRule.onNodeWithTag("history_error_card").assertIsDisplayed()
        composeRule.onNodeWithTag("history_error_reset_button").performClick()
        composeRule.waitForIdle()
        assertEquals(HistoryListState.Empty, vm.uiState.value.historyState)
        composeRule.onNodeWithTag("history_empty_card").assertIsDisplayed()
    }

    @Test
    fun `history list renders all 5 items immediately without delay and updates cleanly across mode switches`() {
        val vm = FireControlViewModel(app)
        repeat(5) { idx ->
            vm.selectField(ActiveField.TARGET_X)
            vm.onClear()
            vm.onDigitPress("${512 + idx * 128}")
            vm.calculateSolution()
        }
        assertEquals(5, vm.uiState.value.history.size)
        assertTrue(vm.uiState.value.historyState is HistoryListState.Ready)

        composeRule.setContent {
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Navigate directly from Results to History -> ALL 5 entries must exist immediately without delay
        composeRule.onNodeWithTag("results_history_button").performClick()
        composeRule.waitForIdle()
        for (i in 0 until 5) {
            composeRule.onNodeWithTag("history_entry_$i").performScrollTo().assertIsDisplayed()
        }

        // Selecting an entry navigates cleanly back to INPUT, populates fields, and clears stale calculationResult
        composeRule.onNodeWithTag("history_entry_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.INPUT, vm.uiState.value.screenMode)
        assertNull(vm.uiState.value.calculationResult)

        // Switching to MS shows isolated empty history (no leaked MK6 items)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(HistoryListState.Empty, vm.uiState.value.historyState)
        composeRule.onNodeWithTag("history_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_empty_card").assertIsDisplayed()

        // Returning to INPUT & MK6 restores all 5 unique MK6 entries cleanly
        composeRule.onNodeWithTag("history_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(5, vm.uiState.value.history.size)
        assertEquals(5, vm.uiState.value.history.map { it.id }.distinct().size)
    }
}
