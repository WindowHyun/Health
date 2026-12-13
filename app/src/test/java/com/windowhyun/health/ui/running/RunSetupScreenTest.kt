package com.windowhyun.health.ui.running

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
import com.windowhyun.health.data.tracking.RunTracker
import com.windowhyun.health.domain.model.LocationSample
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.domain.repository.LocationTracker
import com.windowhyun.health.domain.repository.StepCounter
import com.windowhyun.health.service.RunServiceController
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import com.windowhyun.health.ui.screenshot.waitFor
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 러닝 시작 화면: 목표 칩과, 위치 권한 요청이 막혔을 때의 안내. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class RunSetupScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: ScreenshotFixture
    private lateinit var context: Context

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

    private fun showSetup(goal: RunGoalType): RunSetupViewModel {
        val location = object : LocationTracker {
            override fun isLocationAvailable() = true
            override fun hasLocationPermission() = true
            override fun locationUpdates(intervalMillis: Long) = emptyFlow<LocationSample>()
        }
        val viewModel = RunSetupViewModel(
            location, steps, RunServiceController(context),
            RunTracker(fixture.runs, fixture.settings, steps), fixture.settings,
        )
        viewModel.setGoalType(goal)
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    RunSetupScreen(onRunStarted = {}, viewModel = viewModel)
                }
            }
        }
        waitFor { viewModel.uiState.value.goalType == goal }
        compose.waitForIdle()
        return viewModel
    }

    @Test
    fun `a distance preset sets the goal in one tap`() {
        val viewModel = showSetup(RunGoalType.DISTANCE)
        assertThat(viewModel.uiState.value.goalDistanceKm).isEqualTo(5.0)

        compose.onNodeWithText("10km").performClick()
        waitFor { viewModel.uiState.value.goalDistanceKm == 10.0 }
        assertThat(viewModel.uiState.value.goalDistanceKm).isEqualTo(10.0)

        compose.onNodeWithText("하프").performClick()
        waitFor { viewModel.uiState.value.goalDistanceKm == 21.1 }
        assertThat(viewModel.uiState.value.goalDistanceKm).isEqualTo(21.1)
    }

    @Test
    fun `a time preset sets the goal in one tap`() {
        val viewModel = showSetup(RunGoalType.DURATION)

        compose.onNodeWithText("45분").performClick()
        waitFor { viewModel.uiState.value.goalDurationMinutes == 45 }
        assertThat(viewModel.uiState.value.goalDurationMinutes).isEqualTo(45)
    }

    @Test
    fun `when the system will not ask again the card sends the runner to app settings`() {
        var openedSettings = 0
        var requested = 0
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                GpsStatusCard(
                    hasPermission = false,
                    gpsEnabled = true,
                    permissionBlocked = true,
                    onRequestPermission = { requested++ },
                    onOpenAppSettings = { openedSettings++ },
                    onOpenLocationSettings = {},
                )
            }
        }

        compose.onNodeWithText("권한 허용하기").assertDoesNotExist()
        compose.onNodeWithText("앱 설정 열기").assertIsDisplayed().performClick()
        assertThat(openedSettings).isEqualTo(1)
        assertThat(requested).isEqualTo(0)
    }

    @Test
    fun `before it is blocked the card asks for the permission`() {
        var requested = 0
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                GpsStatusCard(
                    hasPermission = false,
                    gpsEnabled = true,
                    permissionBlocked = false,
                    onRequestPermission = { requested++ },
                    onOpenAppSettings = {},
                    onOpenLocationSettings = {},
                )
            }
        }

        compose.onNodeWithText("앱 설정 열기").assertDoesNotExist()
        compose.onNodeWithText("권한 허용하기").performClick()
        assertThat(requested).isEqualTo(1)
    }
}
