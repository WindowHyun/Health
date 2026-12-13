package com.windowhyun.health.ui.history

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.ui.navigation.Routes
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import com.windowhyun.health.ui.screenshot.waitFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 지난 운동 상세와 기록의 종목 탭: 통계 이름이 헷갈리지 않고, 장식 화살표는 화면 읽기 도구에서 빠진다. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h1200dp-xxhdpi")
class HistoryDetailScreensTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var fixture: ScreenshotFixture
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fixture = ScreenshotFixture(context)
        fixture.seed()
    }

    @After
    fun tearDown() = fixture.close()

    @Test
    fun `workout detail names the rep total as total reps`() {
        val viewModel = WorkoutDetailViewModel(
            fixture.workouts, fixture.settings, SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to 1L)), appScope,
        )
        compose.setContent {
            HealthTheme { WorkoutDetailScreen(onBack = {}, onOpenExercise = {}, viewModel = viewModel) }
        }
        waitFor { viewModel.uiState.value.workout != null }
        compose.waitForIdle()

        // "반복" 만으로는 세트 안의 반복 횟수와 합계가 구분되지 않는다.
        compose.onNodeWithText("총 횟수").assertIsDisplayed()
        compose.onNodeWithText("반복").assertDoesNotExist()
    }

    @Test
    fun `exercise tab rows have no read-aloud arrow but still open the exercise`() {
        val viewModel = HistoryViewModel(fixture.workouts, fixture.runs, fixture.settings)
        viewModel.setMode(HistoryMode.EXERCISES)
        var opened: Long? = null
        compose.setContent {
            HealthTheme {
                HistoryScreen(onOpenWorkout = {}, onOpenRun = {}, onOpenExercise = { opened = it }, viewModel = viewModel)
            }
        }
        waitFor { compose.onAllNodesWithText("벤치프레스").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()

        // 화살표는 장식이라 화면 읽기 도구가 "화살표"라고 읽을 이유가 없다.
        compose.onAllNodesWithText("→").assertCountEquals(0)
        // 그래도 줄 전체를 누르면 종목 기록이 열린다.
        compose.onNodeWithText("벤치프레스").performClick()
        assertThat(opened).isNotNull()
    }
}
