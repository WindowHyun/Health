package com.windowhyun.health.ui.running

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.DistanceUnit
import com.windowhyun.health.data.tracking.RunTracker
import com.windowhyun.health.domain.model.LocationSample
import com.windowhyun.health.domain.model.RunGoal
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.domain.model.RunStatus
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.domain.repository.StepCounter
import com.windowhyun.health.service.RunServiceController
import com.windowhyun.health.service.RunTrackingService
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 러닝 종료는 이어서 기록할 수 없는 동작이다. 달리다 손이 흔들려 "종료"를 눌러도
 * 바로 끝나지 않고 한 번 묻는지, 그리고 묻는 동안에는 서비스에 아무 명령도 가지 않는지 확인한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class RunFinishConfirmTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: ScreenshotFixture
    private lateinit var context: Context
    private var now = 0L

    private val steps = object : StepCounter {
        override fun isAvailable() = true
        override fun hasPermission() = true
        override fun cumulativeSteps() = emptyFlow<Long>()
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fixture = ScreenshotFixture(context)
    }

    @After
    fun tearDown() = fixture.close()

    /** 일시정지한 러닝 화면을 띄운다. "계속"과 "종료"가 함께 보이는 상태다. */
    private fun showPausedRun() {
        val tracker = RunTracker(fixture.runs, fixture.settings, steps) { now }
        runBlocking {
            tracker.start(RunGoal(RunGoalType.DISTANCE, 5_000.0))
            tracker.onLocation(LocationSample(37.5, 127.0, accuracyMeters = 6f, timestamp = 0))
            repeat(10) { i ->
                now += 30_000
                tracker.onLocation(LocationSample(37.5 + (i + 1) * 0.0009, 127.0, accuracyMeters = 6f, timestamp = now))
            }
            tracker.pause()
        }
        val viewModel = RunActiveViewModel(tracker, fixture.settings, RunServiceController(context))
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    RunActiveScreen(onFinished = {}, viewModel = viewModel)
                }
            }
        }
        waitFor { viewModel.uiState.value.tracking.status == RunStatus.PAUSED }
        compose.waitForIdle()
    }

    /** 지금까지 서비스로 보낸 명령(Intent action)을 꺼낸다. */
    private fun sentCommands(): List<String?> {
        val shadow = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        return generateSequence { shadow.nextStartedService }.map { it.action }.toList()
    }

    @Test
    fun `pressing end asks before ending`() {
        showPausedRun()
        compose.onNodeWithText("종료").performClick()

        compose.onNodeWithText("러닝을 끝낼까요?").assertIsDisplayed()
        // 본문은 끝내면 어떻게 되는지를 알려 준다(화면 읽기 도구가 읽는 글자는 원래 문장이다).
        compose.onNodeWithText("끝내면 이어서 기록할 수 없습니다.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("저장하거나 지울 수 있습니다.", substring = true).assertIsDisplayed()
        assertThat(sentCommands()).doesNotContain(RunTrackingService.ACTION_STOP)
    }

    @Test
    fun `cancel keeps the run going`() {
        showPausedRun()
        compose.onNodeWithText("종료").performClick()
        compose.onNodeWithText("취소").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("러닝을 끝낼까요?").assertDoesNotExist()
        compose.onNodeWithText("계속").assertIsDisplayed()
        assertThat(sentCommands()).doesNotContain(RunTrackingService.ACTION_STOP)
    }

    @Test
    fun `confirming ends the run`() {
        showPausedRun()
        compose.onNodeWithText("종료").performClick()
        compose.onNodeWithText("러닝 종료").performClick()
        compose.waitForIdle()

        assertThat(sentCommands()).contains(RunTrackingService.ACTION_STOP)
    }

    @Test
    fun `goal progress text for a distance goal`() {
        val text = goalProgressText(RunGoal(RunGoalType.DISTANCE, 15_000.0), 12_400.0, 3_000L, DistanceUnit.KM)
        assertThat(text).isEqualTo("12.40 / 15.00km")
    }

    @Test
    fun `goal progress text for a time goal`() {
        val text = goalProgressText(RunGoal(RunGoalType.DURATION, 2_700.0), 0.0, 2_300L, DistanceUnit.KM)
        assertThat(text).isEqualTo("38:20 / 45:00")
    }

    @Test
    fun `a free run has no goal text`() {
        assertThat(goalProgressText(RunGoal(RunGoalType.FREE, 0.0), 1_000.0, 300L, DistanceUnit.KM)).isEmpty()
    }
}
