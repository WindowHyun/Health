package com.windowhyun.health.ui.home

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.domain.model.RunGoal
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import com.windowhyun.health.ui.screenshot.waitFor
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 홈의 세 가지 모습: 평소 · 운동과 러닝이 진행 중 · 처음 설치.
 * 진행 중에는 "시작" 이 아니라 "이어하기" 만 눈에 띄어야 하고, 처음 설치에는 다음에 할 일을 눌러 갈 수 있어야 한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h2000dp")
class HomeStatesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: ScreenshotFixture
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        fixture = ScreenshotFixture(ApplicationProvider.getApplicationContext<Context>())
        viewModel = HomeViewModel(fixture.workouts, fixture.routines, fixture.runs, fixture.settings, fixture.tracker)
    }

    @After
    fun tearDown() = fixture.close()

    private fun show(onCreateRoutine: () -> Unit = {}) {
        compose.setContent {
            HealthTheme {
                HomeScreen(
                    onOpenSettings = {},
                    onStartWorkout = {},
                    onOpenGym = {},
                    onOpenRunning = {},
                    onOpenRunResult = {},
                    onOpenWorkout = {},
                    onOpenRun = {},
                    onCreateRoutine = onCreateRoutine,
                    viewModel = viewModel,
                )
            }
        }
    }

    @Test
    fun `an ordinary day offers the routine and both start tiles`() {
        fixture.seed()
        show()
        waitFor { viewModel.uiState.value.recentRuns.isNotEmpty() }
        compose.waitForIdle()

        compose.onNodeWithText("오늘의 루틴").assertIsDisplayed()
        compose.onNodeWithText("운동 시작").assertIsDisplayed()
        compose.onNodeWithText("기록 시작").assertIsDisplayed()
        compose.onAllNodesWithText("진행 중").assertCountEquals(0)
    }

    @Test
    fun `while a workout and a run are in progress the home only offers to continue`() {
        fixture.seed()
        runBlocking {
            fixture.workouts.startWorkout(fixture.todayRoutineId)
            fixture.tracker.start(RunGoal(RunGoalType.FREE, 0.0))
        }
        show()
        waitFor { viewModel.uiState.value.activeWorkout != null && viewModel.uiState.value.activeRun.isActive }
        compose.waitForIdle()

        compose.onNodeWithText("이어하기").assertIsDisplayed()
        compose.onNodeWithText("돌아가기").assertIsDisplayed()
        // 시작 버튼이 막힌 채로 남아 있던 오늘의 루틴 카드는 숨는다.
        compose.onAllNodesWithText("오늘의 루틴").assertCountEquals(0)
        // 이미 하고 있는 것에 "시작"이라고 말하지 않는다.
        compose.onAllNodesWithText("운동 시작").assertCountEquals(0)
        compose.onAllNodesWithText("기록 시작").assertCountEquals(0)
        compose.onAllNodesWithText("진행 중").assertCountEquals(2)
    }

    @Test
    fun `a new install can create the first routine from the empty list`() {
        var created = 0
        show(onCreateRoutine = { created++ })
        compose.waitForIdle()

        compose.onNodeWithText("아직 기록이 없습니다").assertIsDisplayed()
        compose.onNodeWithText("루틴을 만들고 첫 운동을 시작해 보세요.").assertIsDisplayed()
        compose.onNodeWithText("루틴 만들기").performClick()

        assertThat(created).isEqualTo(1)
    }
}
