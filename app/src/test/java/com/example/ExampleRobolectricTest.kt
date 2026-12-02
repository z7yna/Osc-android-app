package com.example

import android.app.Application
import android.content.Context
import android.provider.Settings
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.MK6Memory
import com.example.data.MSMemory
import com.example.data.SFMemory
import com.example.domain.CannonOriginVariant
import com.example.domain.FireMode
import com.example.ui.FireControlUiState
import com.example.ui.FireControlViewModel
import com.example.ui.ScreenMode
import com.example.ui.components.ActiveField
import com.example.ui.components.GlassActionButton
import com.example.ui.haptics.HapticEventType
import com.example.ui.haptics.HapticFeedbackManager
import com.example.ui.haptics.LocalHapticManager
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.LocalPopupMetrics
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PopupLayoutMetrics
import androidx.compose.foundation.background
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
        Settings.System.putInt(app.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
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
    fun `haptic manager respects system toggle deduplicates repeats and fires once on tap and long press`() {
        var nowMs = 1000L
        val view = View(app)
        val manager = HapticFeedbackManager(app, view) { nowMs }

        // Normal tap: 1 pulse, duplicate within dedupe window suppressed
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
        nowMs += 50L // still holding within long press dedupe window
        manager.performLongPress()
        assertEquals(1, manager.longPressCount)

        // System setting disabled -> 0 further dispatches
        val beforeDisabled = manager.totalDispatchedCount
        Settings.System.putInt(app.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 0)
        nowMs += 500L
        manager.performTap()
        manager.performLongPress()
        manager.performSelection()
        assertEquals(beforeDisabled, manager.totalDispatchedCount)

        // Compose UI test: tap triggers 1 TAP, long-press triggers 1 LONG_PRESS, drag-cancel triggers 0
        Settings.System.putInt(app.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
        var simClock = 5000L
        val uiManager = HapticFeedbackManager(app, view) { simClock }
        var clickCount = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalHapticManager provides uiManager) {
                MyApplicationTheme {
                    GlassActionButton(
                        text = "TEST BTN",
                        onClick = { clickCount++ },
                        modifier = Modifier.testTag("test_haptic_btn")
                    )
                }
            }
        }

        // Single tap
        composeRule.onNodeWithTag("test_haptic_btn").performClick()
        assertEquals(1, clickCount)
        assertEquals(1, uiManager.tapCount)
        assertEquals(0, uiManager.longPressCount)

        // Long press -> 1 LONG_PRESS, does NOT trigger onClick
        simClock += 1000L
        composeRule.onNodeWithTag("test_haptic_btn").performTouchInput {
            longClick()
        }
        assertEquals(1, clickCount)
        assertEquals(1, uiManager.longPressCount)
        assertEquals(HapticEventType.LONG_PRESS, uiManager.lastEvent)

        // Cancelled gesture (move far outside bounds before lifting) -> 0 additional haptics
        simClock += 1000L
        val totalBeforeCancel = uiManager.totalDispatchedCount
        composeRule.onNodeWithTag("test_haptic_btn").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, 600f))
            cancel()
        }
        assertEquals(totalBeforeCancel, uiManager.totalDispatchedCount)
    }

    @Test
    fun `popup floating window compact dimensions render all screens keypad drawer and radar safely`() {
        val vm = FireControlViewModel(app)

        composeRule.setContent {
            val metrics = PopupLayoutMetrics(maxWidth = 270.dp, maxHeight = 360.dp)
            val view = androidx.compose.ui.platform.LocalView.current
            val context = LocalContext.current
            val haptic = HapticFeedbackManager(context, view)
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

        // Navigate back to Inputs, then open HistoryScreen in compact popup window
        composeRule.onNodeWithTag("back_to_inputs_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.INPUT, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("history_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ScreenMode.HISTORY, vm.uiState.value.screenMode)
        composeRule.onNodeWithTag("history_view").assertIsDisplayed()
        composeRule.onNodeWithTag("history_entry_0").assertIsDisplayed()
    }
}
