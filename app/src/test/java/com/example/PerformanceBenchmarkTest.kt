package com.example

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.domain.CannonOriginVariant
import com.example.ui.FireControlViewModel
import com.example.ui.components.AmoledRedAtmosphereBackground
import com.example.ui.components.GlassActionButton
import com.example.ui.components.LiquidCircularPlayButton
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LocalPrismBackdropState
import com.example.ui.components.PrismBackdropState
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.MyApplicationTheme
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
class PerformanceBenchmarkTest {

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

    private fun measureFrames(frames: Int, stepMs: Long = 16L): Double {
        val start = System.nanoTime()
        for (i in 0 until frames) {
            composeRule.mainClock.advanceTimeBy(stepMs)
            composeRule.waitForIdle()
        }
        return (System.nanoTime() - start) / 1_000_000.0
    }

    private fun usedHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        return rt.totalMemory() - rt.freeMemory()
    }

    @Test
    fun `01_profile_startup_idle_and_navigation`() {
        val t0 = System.nanoTime()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller.pause().stop().destroy()
        val activityStartupMs = (System.nanoTime() - t0) / 1_000_000.0

        val vm = FireControlViewModel(app)
        var rootCompositions = 0
        val tCompose0 = System.nanoTime()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SideEffect { rootCompositions++ }
            MyApplicationTheme {
                FireControlApp(viewModel = vm)
            }
        }
        composeRule.waitForIdle()
        val firstComposeMs = (System.nanoTime() - tCompose0) / 1_000_000.0

        measureFrames(5)
        val heapBeforeIdle = usedHeapBytes()
        val compsBeforeIdleInput = rootCompositions
        val idleInput30FramesMs = measureFrames(30)
        val idleInputRecompositions = rootCompositions - compsBeforeIdleInput
        val heapDeltaIdleKb = (usedHeapBytes() - heapBeforeIdle) / 1024.0

        val compsBeforeKeypad = rootCompositions
        val tKeypad0 = System.nanoTime()
        composeRule.onNodeWithTag("origin_x_well").performScrollTo().performClick()
        measureFrames(15)
        composeRule.onNodeWithTag("keypad_snap16").performClick()
        composeRule.onNodeWithTag("keypad_done").performClick()
        measureFrames(15)
        val keypadRoundTripMs = (System.nanoTime() - tKeypad0) / 1_000_000.0
        val keypadRootRecompositions = rootCompositions - compsBeforeKeypad

        val compsBeforeModes = rootCompositions
        val tModes0 = System.nanoTime()
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").performScrollTo().performClick()
        measureFrames(15)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").performScrollTo().performClick()
        measureFrames(15)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").performScrollTo().performClick()
        measureFrames(15)
        val modeSwitchesMs = (System.nanoTime() - tModes0) / 1_000_000.0
        val modeSwitchRootRecompositions = rootCompositions - compsBeforeModes

        val tResults0 = System.nanoTime()
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        measureFrames(20)
        val navToResultsMs = (System.nanoTime() - tResults0) / 1_000_000.0

        val compsBeforeIdleResults = rootCompositions
        val idleResults30FramesMs = measureFrames(30)
        val idleResultsRecompositions = rootCompositions - compsBeforeIdleResults

        val tHistory0 = System.nanoTime()
        composeRule.onNodeWithTag("results_history_button").performClick()
        measureFrames(20)
        composeRule.onNodeWithTag("history_back_button").performClick()
        measureFrames(20)
        val historyRoundTripMs = (System.nanoTime() - tHistory0) / 1_000_000.0

        println(
            "BENCHMARK_E2E " +
                "activityStartupMs=${"%.2f".format(activityStartupMs)} " +
                "firstComposeMs=${"%.2f".format(firstComposeMs)} " +
                "idleInput30FramesMs=${"%.2f".format(idleInput30FramesMs)} " +
                "idleInputRecompositions=$idleInputRecompositions " +
                "heapDeltaIdleKb=${"%.1f".format(heapDeltaIdleKb)} " +
                "keypadRoundTripMs=${"%.2f".format(keypadRoundTripMs)} " +
                "keypadRootRecompositions=$keypadRootRecompositions " +
                "modeSwitchesMs=${"%.2f".format(modeSwitchesMs)} " +
                "modeSwitchRootRecompositions=$modeSwitchRootRecompositions " +
                "navToResultsMs=${"%.2f".format(navToResultsMs)} " +
                "idleResults30FramesMs=${"%.2f".format(idleResults30FramesMs)} " +
                "idleResultsRecompositions=$idleResultsRecompositions " +
                "historyRoundTripMs=${"%.2f".format(historyRoundTripMs)}"
        )

        assertTrue(firstComposeMs > 0.0)
    }

    @Test
    fun `02_profile_isolated_red_roots_background`() {
        composeRule.mainClock.autoAdvance = false
        var rootsRecompositions = 0
        composeRule.setContent {
            SideEffect { rootsRecompositions++ }
            MyApplicationTheme {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    AmoledRedAtmosphereBackground()
                }
            }
        }
        composeRule.waitForIdle()
        measureFrames(5)
        val rootsBefore = rootsRecompositions
        val isolatedRoots30FramesMs = measureFrames(30)
        val isolatedRootsRecompositions = rootsRecompositions - rootsBefore
        println(
            "BENCHMARK_ROOTS " +
                "isolatedRoots30FramesMs=${"%.2f".format(isolatedRoots30FramesMs)} " +
                "isolatedRootsRecompositions=$isolatedRootsRecompositions"
        )
        assertTrue(isolatedRoots30FramesMs >= 0.0)
    }

    @Test
    fun `03_profile_isolated_liquid_glass_surfaces`() {
        composeRule.mainClock.autoAdvance = false
        var glassCompositions = 0
        val backdrop = PrismBackdropState().apply {
            rootWidthPx = 1080f
            rootHeightPx = 2400f
        }
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPrismBackdropState provides backdrop,
                LocalReducedMotion provides false
            ) {
                MyApplicationTheme {
                    Column(modifier = Modifier.size(390.dp, 844.dp)) {
                        repeat(4) { idx ->
                            LiquidGlassSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .testTag("glass_card_$idx"),
                                isHighlighted = idx == 0
                            ) {
                                SideEffect { if (idx == 0) glassCompositions++ }
                                Text("GLASS CARD $idx")
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        measureFrames(5)
        val glassBefore = glassCompositions
        val isolatedGlassStack30FramesMs = measureFrames(30)
        val isolatedGlassIdleCompositions = glassCompositions - glassBefore

        val compsBeforeTouch = glassCompositions
        composeRule.onNodeWithTag("glass_card_0").performTouchInput { down(center) }
        measureFrames(6)
        composeRule.onNodeWithTag("glass_card_0").performTouchInput { up() }
        val glassTouchMs = measureFrames(10)
        val isolatedGlassTouchCompositions = glassCompositions - compsBeforeTouch

        println(
            "BENCHMARK_GLASS " +
                "isolatedGlassStack30FramesMs=${"%.2f".format(isolatedGlassStack30FramesMs)} " +
                "isolatedGlassIdleCompositions=$isolatedGlassIdleCompositions " +
                "glassTouchMs=${"%.2f".format(glassTouchMs)} " +
                "isolatedGlassTouchCompositions=$isolatedGlassTouchCompositions"
        )
        assertTrue(isolatedGlassStack30FramesMs >= 0.0)
    }

    @Test
    fun `04_profile_isolated_buttons_press_and_ambient`() {
        composeRule.mainClock.autoAdvance = false
        var hostCompositions = 0
        composeRule.setContent {
            SideEffect { hostCompositions++ }
            MyApplicationTheme {
                Column(modifier = Modifier.size(360.dp, 320.dp)) {
                    LiquidCircularPlayButton(onClick = {}, enabled = true)
                    GlassActionButton(
                        text = "ACTION",
                        onClick = {},
                        modifier = Modifier.testTag("bench_action_btn")
                    )
                    LiquidGlassPill(
                        label = "CHIP",
                        isSelected = true,
                        onClick = {},
                        modifier = Modifier.testTag("bench_pill_btn")
                    )
                }
            }
        }
        composeRule.waitForIdle()
        measureFrames(5)
        val compsBeforeAmbient = hostCompositions
        val buttonsAmbient30FramesMs = measureFrames(30)
        val buttonsAmbientCompositions = hostCompositions - compsBeforeAmbient

        val compsBeforePress = hostCompositions
        val tPress0 = System.nanoTime()
        composeRule.onNodeWithTag("bench_action_btn").performTouchInput { down(center) }
        measureFrames(4)
        composeRule.onNodeWithTag("bench_action_btn").performTouchInput { up() }
        measureFrames(12)
        composeRule.onNodeWithTag("bench_pill_btn").performTouchInput { down(center) }
        measureFrames(4)
        composeRule.onNodeWithTag("bench_pill_btn").performTouchInput { up() }
        measureFrames(12)
        val buttonsPressJumpMs = (System.nanoTime() - tPress0) / 1_000_000.0
        val buttonsPressCompositions = hostCompositions - compsBeforePress

        println(
            "BENCHMARK_BUTTONS " +
                "buttonsAmbient30FramesMs=${"%.2f".format(buttonsAmbient30FramesMs)} " +
                "buttonsAmbientCompositions=$buttonsAmbientCompositions " +
                "buttonsPressJumpMs=${"%.2f".format(buttonsPressJumpMs)} " +
                "buttonsPressCompositions=$buttonsPressCompositions"
        )
        assertTrue(buttonsAmbient30FramesMs >= 0.0)
    }

    @Test
    fun `05_profile_scroll_induced_root_recompositions`() {
        val vm = FireControlViewModel(app)
        var rootCompositions = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SideEffect { rootCompositions++ }
            MyApplicationTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    FireControlApp(viewModel = vm)
                }
            }
        }
        composeRule.waitForIdle()
        measureFrames(5)
        val compsBeforeScroll = rootCompositions
        val tScroll0 = System.nanoTime()
        composeRule.onRoot().performTouchInput { swipeUp() }
        measureFrames(15)
        composeRule.onRoot().performTouchInput { swipeDown() }
        measureFrames(15)
        val scrollCycleMs = (System.nanoTime() - tScroll0) / 1_000_000.0
        val rootScrollTriggeredRecompositions = rootCompositions - compsBeforeScroll

        println(
            "BENCHMARK_SCROLL " +
                "scrollCycleMs=${"%.2f".format(scrollCycleMs)} " +
                "rootScrollTriggeredRecompositions=$rootScrollTriggeredRecompositions"
        )
        assertTrue(scrollCycleMs >= 0.0)
    }

    @Test
    fun `06_profile_passcode_drawer_morph`() {
        val vm = FireControlViewModel(app)
        var rootCompositions = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SideEffect { rootCompositions++ }
            MyApplicationTheme {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    FireControlApp(viewModel = vm)
                }
            }
        }
        composeRule.waitForIdle()
        measureFrames(5)

        val compsBeforeDrawer = rootCompositions
        val t0 = System.nanoTime()
        composeRule.onNodeWithTag("passcode_well").performScrollTo().performClick()
        measureFrames(15)
        composeRule.onNodeWithTag("close_passcode_drawer").performClick()
        measureFrames(15)
        val drawerRoundTripMs = (System.nanoTime() - t0) / 1_000_000.0
        val drawerRootRecompositions = rootCompositions - compsBeforeDrawer

        println(
            "BENCHMARK_DRAWER " +
                "drawerRoundTripMs=${"%.2f".format(drawerRoundTripMs)} " +
                "drawerRootRecompositions=$drawerRootRecompositions"
        )
        assertTrue(drawerRoundTripMs >= 0.0)
    }
}
