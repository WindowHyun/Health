package com.windowhyun.health.ui.screenshot

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import com.windowhyun.health.ui.share.RunShareCard
import com.windowhyun.health.ui.share.RunCardData
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.DistanceUnit
import com.windowhyun.health.data.tracking.RunTracker
import com.windowhyun.health.domain.model.LocationSample
import com.windowhyun.health.domain.model.RunGoal
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.domain.model.RunLap
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.domain.repository.LocationTracker
import com.windowhyun.health.domain.repository.StepCounter
import com.windowhyun.health.service.RunServiceController
import com.windowhyun.health.ui.running.RunActiveScreen
import com.windowhyun.health.ui.running.GpsStatusCard
import com.windowhyun.health.ui.running.RunActiveViewModel
import com.windowhyun.health.ui.running.RunRouteSection
import com.windowhyun.health.ui.running.RunHeadline
import com.windowhyun.health.ui.running.RunSetupScreen
import com.windowhyun.health.ui.running.RunSetupViewModel
import com.windowhyun.health.ui.running.RunStatGrid
import com.windowhyun.health.ui.running.runLapItems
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

/** 러닝 화면(시작 · 진행 · 결과)을 build/screenshots 에 남긴다. 눈으로 보는 용도다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class RunScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: ScreenshotFixture
    private lateinit var context: Context
    private var now = 0L

    private val noSteps = object : StepCounter {
        override fun isAvailable() = true
        override fun hasPermission() = true
        override fun cumulativeSteps() = emptyFlow<Long>()
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fixture = ScreenshotFixture(context)
        fixture.seed()
    }

    @After
    fun tearDown() = fixture.close()

    /** 약 2.4km 를 5'30" 페이스로 달린 상태(Lap 2개)를 만든다. */
    private fun runTracker(): RunTracker {
        val tracker = RunTracker(fixture.runs, fixture.settings, noSteps) { now }
        runBlocking {
            tracker.start(RunGoal(RunGoalType.DISTANCE, 5_000.0))
            tracker.onLocation(LocationSample(37.5, 127.0, accuracyMeters = 6f, timestamp = 0))
            repeat(24) { i ->
                now += 33_000
                tracker.onLocation(
                    LocationSample(37.5 + (i + 1) * 0.000899, 127.0, accuracyMeters = 6f, timestamp = now),
                )
            }
        }
        return tracker
    }

    private fun show(dark: Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            HealthTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }

    private fun active(name: String, dark: Boolean) {
        val tracker = runTracker()
        val viewModel = RunActiveViewModel(tracker, fixture.settings, RunServiceController(context))
        show(dark) { RunActiveScreen(onFinished = {}, viewModel = viewModel) }
        waitFor { viewModel.uiState.value.tracking.distanceMeters > 0 }
        compose.saveScreenshot(name)
    }

    private fun setup(name: String, dark: Boolean, gpsOn: Boolean) {
        val location = object : LocationTracker {
            override fun isLocationAvailable() = gpsOn
            override fun hasLocationPermission() = true
            override fun locationUpdates(intervalMillis: Long) = emptyFlow<LocationSample>()
        }
        val viewModel = RunSetupViewModel(
            location, noSteps, RunServiceController(context),
            RunTracker(fixture.runs, fixture.settings, noSteps), fixture.settings,
        )
        viewModel.setGoalType(RunGoalType.DISTANCE)
        show(dark) { RunSetupScreen(onRunStarted = {}, viewModel = viewModel) }
        waitFor { viewModel.uiState.value.goalType == RunGoalType.DISTANCE }
        compose.saveScreenshot(name)
    }

    /** 저장된 러닝의 결과 · 상세가 공유하는 부분(머리글 · 지표 · 구간). 지도는 빼고 그린다. */
    private fun result(name: String, dark: Boolean) {
        val run = runBlocking { fixture.runs.getRun(1)!! }.copy(
            laps = listOf(
                RunLap(id = 1, lapNumber = 1, distanceMeters = 1000.0, durationSeconds = 322, paceSecPerKm = 322.0),
                RunLap(id = 2, lapNumber = 2, distanceMeters = 1000.0, durationSeconds = 311, paceSecPerKm = 311.0),
                RunLap(id = 3, lapNumber = 3, distanceMeters = 1000.0, durationSeconds = 338, paceSecPerKm = 338.0),
                RunLap(id = 4, lapNumber = 4, distanceMeters = 1000.0, durationSeconds = 329, paceSecPerKm = 329.0),
            ),
            steps = 9_400,
        )
        show(dark) {
            LazyColumn(
                modifier = Modifier.padding(0.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                item { RunHeadline("2026년 10월 1일 목요일 07:12", run.distanceMeters, DistanceUnit.KM) }
                item { RunStatGrid(run = run, distanceUnit = DistanceUnit.KM) }
                runLapItems(laps = run.laps, distanceUnit = DistanceUnit.KM)
            }
        }
        compose.saveScreenshot(name)
    }

    /** 진행 화면의 상태를 바꿔 가며 찍는다. [mutate] 는 달린 뒤 시각을 [now] 로 옮기고 tracker 를 만진다. */
    private fun activeState(
        name: String,
        dark: Boolean,
        openMap: Boolean = false,
        fontScale: Float = 1f,
        mutate: suspend (RunTracker) -> Unit = {},
    ) {
        val tracker = runTracker()
        runBlocking { mutate(tracker) }
        val viewModel = RunActiveViewModel(tracker, fixture.settings, RunServiceController(context))
        show(dark) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                RunActiveScreen(onFinished = {}, viewModel = viewModel)
            }
        }
        waitFor { viewModel.uiState.value.tracking.distanceMeters > 0 }
        if (openMap) {
            compose.onNodeWithText("지도").performClick()
            compose.waitForIdle()
        }
        compose.saveScreenshot(name)
    }

    /** 멈춰서 8초가 지나면 저절로 일시정지한다. */
    private suspend fun autoPause(tracker: RunTracker) {
        now += 9_000
        tracker.tick()
    }

    /** 위치가 15초 넘게 안 들어오면 "신호 없음". */
    private suspend fun loseSignal(tracker: RunTracker) {
        now += 20_000
        tracker.tick()
    }

    private fun routeSection(name: String, dark: Boolean) {
        val run = runBlocking { fixture.runs.getRun(1)!! }
        show(dark) {
            Box(modifier = Modifier.padding(20.dp)) { RunRouteSection(run = run, distanceUnit = DistanceUnit.KM) }
        }
        compose.saveScreenshot(name)
    }

    private fun blockedCard(name: String, dark: Boolean) {
        show(dark) {
            Box(modifier = Modifier.padding(20.dp)) {
                GpsStatusCard(
                    hasPermission = false,
                    gpsEnabled = true,
                    permissionBlocked = true,
                    onRequestPermission = {},
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                )
            }
        }
        compose.saveScreenshot(name)
    }

    /** 공유용 러닝 카드. 360x450dp 로 그대로 그려 본다. */
    private fun shareCard(name: String, withRoute: Boolean, best: Boolean) {
        val run = runBlocking { fixture.runs.getRun(1)!! }.let { if (withRoute) it else it.copy(route = emptyList()) }
        val data = RunCardData.from(run, DistanceUnit.KM, isPersonalBest = best)
        show(false) {
            Box(modifier = Modifier.size(360.dp, 450.dp)) { RunShareCard(data) }
        }
        compose.saveScreenshot(name)
    }

    @Test fun `active map light`() = activeState("run_active_map_light", dark = false, openMap = true)
    @Test fun `active map dark`() = activeState("run_active_map_dark", dark = true, openMap = true)
    @Test fun `active paused light`() = activeState("run_active_paused_light", dark = false) { it.pause() }
    @Test fun `active auto paused light`() = activeState("run_active_autopaused_light", dark = false) { autoPause(it) }
    @Test fun `active auto paused map dark`() =
        activeState("run_active_autopaused_map_dark", dark = true, openMap = true) { autoPause(it) }
    @Test fun `active signal lost light`() = activeState("run_active_signal_lost_light", dark = false) { loseSignal(it) }
    @Test fun `active signal lost map light`() =
        activeState("run_active_signal_lost_map_light", dark = false, openMap = true) { loseSignal(it) }
    @Test fun `active large font light`() = activeState("run_active_large_font_light", dark = false, fontScale = 1.3f)
    @Test fun `active large font map light`() =
        activeState("run_active_large_font_map_light", dark = false, openMap = true, fontScale = 1.3f)
    @Test fun `route section light`() = routeSection("run_route_section_light", dark = false)
    @Test fun `route section dark`() = routeSection("run_route_section_dark", dark = true)
    @Test fun `permission blocked light`() = blockedCard("run_permission_blocked_light", dark = false)
    @Test fun `permission blocked dark`() = blockedCard("run_permission_blocked_dark", dark = true)
    @Test fun `share card with route`() = shareCard("run_card_route", withRoute = true, best = true)
    @Test fun `share card without route`() = shareCard("run_card_noroute", withRoute = false, best = false)
    @Test fun `active light`() = active("run_active_light", dark = false)
    @Test fun `active dark`() = active("run_active_dark", dark = true)
    @Test fun `setup light`() = setup("run_setup_light", dark = false, gpsOn = true)
    @Test fun `setup gps off dark`() = setup("run_setup_off_dark", dark = true, gpsOn = false)
    @Test fun `result light`() = result("run_result_light", dark = false)
    @Test fun `result dark`() = result("run_result_dark", dark = true)
}
