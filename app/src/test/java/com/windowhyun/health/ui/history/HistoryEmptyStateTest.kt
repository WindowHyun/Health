package com.windowhyun.health.ui.history

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import com.windowhyun.health.ui.screenshot.waitFor
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 기록이 하나도 없는 기록 탭: "비어 있음"에서 끝나지 않고 첫 운동으로 갈 수 있어야 한다. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h1200dp")
class HistoryEmptyStateTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: ScreenshotFixture

    @Before
    fun setUp() {
        fixture = ScreenshotFixture(ApplicationProvider.getApplicationContext<Context>())
    }

    @After
    fun tearDown() = fixture.close()

    @Test
    fun `an empty history leads to the first workout`() {
        val viewModel = HistoryViewModel(fixture.workouts, fixture.runs, fixture.settings, flowOf(LocalDate.now()))
        var started = 0
        compose.setContent {
            HealthTheme {
                HistoryScreen(
                    onOpenWorkout = {},
                    onOpenRun = {},
                    onOpenExercise = {},
                    onStartFirstWorkout = { started++ },
                    viewModel = viewModel,
                )
            }
        }
        waitFor { !viewModel.uiState.value.loading }
        compose.waitForIdle()

        compose.onNodeWithText("저장된 기록이 없습니다").assertIsDisplayed()
        compose.onNodeWithText("첫 운동 시작하기").performClick()
        assertThat(started).isEqualTo(1)
    }

    @Test
    fun `a history with records has no first workout button`() {
        fixture.seed()
        val viewModel = HistoryViewModel(fixture.workouts, fixture.runs, fixture.settings, flowOf(LocalDate.now()))
        compose.setContent {
            HealthTheme {
                HistoryScreen(onOpenWorkout = {}, onOpenRun = {}, onOpenExercise = {}, viewModel = viewModel)
            }
        }
        waitFor { !viewModel.uiState.value.loading && viewModel.uiState.value.totalCount > 0 }
        compose.waitForIdle()

        compose.onNodeWithText("첫 운동 시작하기").assertDoesNotExist()
    }
}
