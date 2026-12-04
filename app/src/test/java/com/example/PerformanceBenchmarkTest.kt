package com.example

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.domain.CannonOriginVariant
import com.example.ui.FireControlViewModel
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

    @Test
    fun `profile startup idle and navigation frame latency`() {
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

        fun measureFrames(frames: Int, stepMs: Long = 16L): Double {
            val start = System.nanoTime()
            for (i in 0 until frames) {
                composeRule.mainClock.advanceTimeBy(stepMs)
                composeRule.waitForIdle()
            }
            return (System.nanoTime() - start) / 1_000_000.0
        }

        // Warm-up 5 frames
        measureFrames(5)
        val compsBeforeIdleInput = rootCompositions
        val idleInput30FramesMs = measureFrames(30)
        val idleInputRecompositions = rootCompositions - compsBeforeIdleInput

        // Keypad open & ±16 snap typing
        val tKeypad0 = System.nanoTime()
        composeRule.onNodeWithTag("origin_x_well").performScrollTo().performClick()
        measureFrames(15)
        composeRule.onNodeWithTag("keypad_snap16").performClick()
        composeRule.onNodeWithTag("keypad_done").performClick()
        measureFrames(15)
        val keypadRoundTripMs = (System.nanoTime() - tKeypad0) / 1_000_000.0

        // Mode switches
        val tModes0 = System.nanoTime()
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MS.id}").performScrollTo().performClick()
        measureFrames(15)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_SFC.id}").performScrollTo().performClick()
        measureFrames(15)
        composeRule.onNodeWithTag("variant_${CannonOriginVariant.OSC_MK6.id}").performScrollTo().performClick()
        measureFrames(15)
        val modeSwitchesMs = (System.nanoTime() - tModes0) / 1_000_000.0

        // INPUT -> RESULTS navigation + idle Results frames
        val tResults0 = System.nanoTime()
        composeRule.onNodeWithTag("calculate_play_button").performScrollTo().performClick()
        measureFrames(20)
        val navToResultsMs = (System.nanoTime() - tResults0) / 1_000_000.0

        val compsBeforeIdleResults = rootCompositions
        val idleResults30FramesMs = measureFrames(30)
        val idleResultsRecompositions = rootCompositions - compsBeforeIdleResults

        // RESULTS -> HISTORY -> INPUT
        val tHistory0 = System.nanoTime()
        composeRule.onNodeWithTag("results_history_button").performClick()
        measureFrames(20)
        composeRule.onNodeWithTag("history_back_button").performClick()
        measureFrames(20)
        val historyRoundTripMs = (System.nanoTime() - tHistory0) / 1_000_000.0

        println(
            "BENCHMARK_METRICS " +
                "activityStartupMs=${"%.2f".format(activityStartupMs)} " +
                "firstComposeMs=${"%.2f".format(firstComposeMs)} " +
                "idleInput30FramesMs=${"%.2f".format(idleInput30FramesMs)} " +
                "idleInputRecompositions=$idleInputRecompositions " +
                "keypadRoundTripMs=${"%.2f".format(keypadRoundTripMs)} " +
                "modeSwitchesMs=${"%.2f".format(modeSwitchesMs)} " +
                "navToResultsMs=${"%.2f".format(navToResultsMs)} " +
                "idleResults30FramesMs=${"%.2f".format(idleResults30FramesMs)} " +
                "idleResultsRecompositions=$idleResultsRecompositions " +
                "historyRoundTripMs=${"%.2f".format(historyRoundTripMs)}"
        )

        assertTrue(firstComposeMs > 0.0)
    }
}
