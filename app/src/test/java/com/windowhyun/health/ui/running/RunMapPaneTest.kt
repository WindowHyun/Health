package com.windowhyun.health.ui.running

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.data.tracking.RunTracker
import com.windowhyun.health.domain.model.LocationSample
import com.windowhyun.health.domain.model.RunGoal
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.domain.repository.StepCounter
import com.windowhyun.health.service.RunServiceController
import com.windowhyun.health.ui.isCutOffOrWrapped
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import com.windowhyun.health.ui.screenshot.waitFor
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 러닝 진행 화면의 지도 쪽 화면.
 * 좁은 폰(360dp)에서 긴 거리와 긴 시간이 잘리지 않는지, 첫 GPS 를 기다리는 동안의 안내, 일시정지 띠를 본다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
class RunMapPaneTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: ScreenshotFixture
    private lateinit var context: Context
    private lateinit var tracker: RunTracker
    private var now = 0L

    private val steps = object : StepCounter {
        override fun isAvailable() = false
        override fun hasPermission() = false
        override fun cumulativeSteps() = emptyFlow<Long>()
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fixture = ScreenshotFixture(context)
        tracker = RunTracker(fixture.runs, fixture.settings, steps) { now }
    }

    @After
    fun tearDown() = fixture.close()

    /** [points] 번 위치를 받아 약 100m 씩, [secondsPerStep] 초 간격으로 달린 기록을 만든다. */
    private fun run(points: Int, secondsPerStep: Long) = runBlocking {
        tracker.start(RunGoal(RunGoalType.FREE, 0.0))
        tracker.onLocation(LocationSample(37.5, 127.0, accuracyMeters = 6f, timestamp = 0))
        repeat(points) { i ->
            now += secondsPerStep * 1_000
            tracker.onLocation(
                LocationSample(37.5 + (i + 1) * 0.0009, 127.0, accuracyMeters = 6f, timestamp = now),
            )
        }
    }

    private fun show(fontScale: Float = 1f): RunActiveViewModel {
        val viewModel = RunActiveViewModel(tracker, fixture.settings, RunServiceController(context))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                HealthTheme(themeMode = ThemeMode.LIGHT) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        RunActiveScreen(onFinished = {}, viewModel = viewModel)
                    }
                }
            }
        }
        waitFor { viewModel.uiState.value.tracking.status != com.windowhyun.health.domain.model.RunStatus.IDLE }
        compose.waitForIdle()
        return viewModel
    }

    /** [text] 가 들어 있는 글자 중 하나라도 잘렸거나 줄이 바뀌었는지. 그런 글자가 하나도 없으면 테스트가 잘못된 것이다. */
    private fun overflows(text: String): Boolean {
        val nodes = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes()
        val layouts = nodes.mapNotNull { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            results.firstOrNull()
        }
        assertThat(layouts).isNotEmpty()
        return layouts.any { it.isCutOffOrWrapped }
    }

    @Test
    fun `a ten kilometer run and a long time are not cut off under the map`() {
        run(points = 105, secondsPerStep = 40) // 약 10.5km, 1시간 10분
        val viewModel = show()
        waitFor { viewModel.uiState.value.tracking.distanceMeters > 10_000 }
        compose.onNodeWithText("지도").performClick()
        compose.waitForIdle()

        assertThat(overflows("10.5")).isFalse()
        assertThat(overflows("km")).isFalse()
        assertThat(overflows(":")).isFalse()
    }

    @Test
    fun `the numbers still fit with a larger system font`() {
        run(points = 105, secondsPerStep = 40)
        val viewModel = show(fontScale = 1.3f)
        waitFor { viewModel.uiState.value.tracking.distanceMeters > 10_000 }
        compose.onNodeWithText("지도").performClick()
        compose.waitForIdle()

        assertThat(overflows("10.5")).isFalse()
        assertThat(overflows("km")).isFalse()
        assertThat(overflows(":")).isFalse()
    }

    @Test
    fun `waiting for the first GPS fix says so instead of showing an empty world map`() {
        runBlocking { tracker.start(RunGoal(RunGoalType.FREE, 0.0)) }
        show()
        compose.onNodeWithText("지도").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("GPS 신호를 찾는 중입니다").assertIsDisplayed()
    }

    @Test
    fun `a paused run is announced above the numbers, and the banner goes away on resume`() {
        run(points = 5, secondsPerStep = 30)
        show()
        compose.onNodeWithText("일시정지 중").assertDoesNotExist()

        runBlocking { tracker.pause() }
        compose.waitUntil(3_000) { compose.onAllNodes(hasText("일시정지 중")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("일시정지 중").assertIsDisplayed()

        runBlocking { tracker.resume() }
        compose.waitUntil(3_000) { compose.onAllNodes(hasText("일시정지 중")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun `the map credits OpenStreetMap and CARTO`() {
        run(points = 5, secondsPerStep = 30)
        show()
        compose.onNodeWithText("지도").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("© OpenStreetMap © CARTO").assertIsDisplayed()
    }
}
