package com.windowhyun.health.ui.session

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.notification.RestTimerNotifier
import com.windowhyun.health.ui.AppFrame
import com.windowhyun.health.ui.components.contentAboveKeyboard
import com.windowhyun.health.ui.dispatchSystemInsets
import com.windowhyun.health.ui.navigation.Routes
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
 * 키보드가 올라왔을 때 운동 화면의 목록이 키보드 바로 위까지 차는지.
 *
 * 기기에서 키보드를 열었더니 목록 끝과 키보드 사이에 휴식 타이머 바 높이만큼 빈 칸이 떴다. 바가 키보드 뒤에 숨은 채
 * 자리만 차지하고 있었기 때문이다. 실제 앱과 같은 틀([AppFrame]) 안에서, 상태 표시줄 · 내비게이션 막대 · 키보드 인셋을
 * 넣고 목록 아래 끝의 위치를 잰다. 화면은 400x800dp(밀도 3)라 1200x2400px 이다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-xxhdpi")
class KeyboardInsetsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var fixture: ScreenshotFixture

    private val screenHeight = 2400
    private val statusBar = 108 // 36dp
    private val navigationBar = 72 // 24dp
    private val keyboard = 1080 // 360dp

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fixture = ScreenshotFixture(context)
        fixture.seed()
    }

    @After
    fun tearDown() = fixture.close()

    private fun showSession(): WorkoutSessionViewModel {
        val workoutId = runBlocking { fixture.workouts.startWorkout(fixture.todayRoutineId) }
        val viewModel = WorkoutSessionViewModel(
            fixture.workouts, fixture.exercises, fixture.settings, RestTimerNotifier(context),
            SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to workoutId)),
        )
        compose.setContent {
            HealthTheme {
                AppFrame(bottomBar = {}) {
                    WorkoutSessionScreen(onFinished = {}, onDiscarded = {}, viewModel = viewModel)
                }
            }
        }
        waitFor { viewModel.uiState.value.workout != null }
        compose.waitForIdle()
        return viewModel
    }

    /** 화면 위쪽부터 목록 아래 끝까지의 거리(px). */
    private fun listBottom(): Float =
        compose.onAllNodes(hasScrollAction())[0].fetchSemanticsNode().boundsInRoot.bottom

    private fun showKeyboard() = compose.dispatchSystemInsets(statusBar, navigationBar, keyboard)

    private fun hideKeyboard() = compose.dispatchSystemInsets(statusBar, navigationBar, keyboardPx = 0)

    @Test
    fun `the list reaches the top of the keyboard and nothing is left in between`() {
        showSession()
        hideKeyboard()
        val restingBottom = listBottom()

        showKeyboard()

        assertThat(listBottom()).isWithin(1f).of((screenHeight - keyboard).toFloat())
        // 키보드를 닫으면 원래 자리로 돌아온다.
        hideKeyboard()
        assertThat(listBottom()).isWithin(1f).of(restingBottom)
    }

    @Test
    fun `a running rest timer shows its chip instead of the bar and still leaves no gap`() {
        val viewModel = showSession()
        viewModel.startRestTimer(90)
        waitFor { viewModel.restTimer.value.visible }
        hideKeyboard()
        compose.onNodeWithText("건너뛰기").assertIsDisplayed()
        val barBottom = listBottom()

        showKeyboard()

        compose.onNodeWithText("건너뛰기").assertDoesNotExist()
        compose.onNodeWithContentDescription("누르면 키보드를 닫고", substring = true).assertIsDisplayed()
        assertThat(listBottom()).isWithin(1f).of((screenHeight - keyboard).toFloat())

        // 키보드를 닫으면 바가 돌아오고 목록은 바 위에서 끝난다.
        hideKeyboard()
        compose.onNodeWithText("건너뛰기").assertIsDisplayed()
        assertThat(listBottom()).isWithin(1f).of(barBottom)
    }

    /** 앱 틀 없이 화면만 그릴 때도(미리보기 · 다른 테스트) 키보드 위에 빈 칸이 생기지 않는다. */
    @Test
    fun `the list reaches the keyboard without the app frame too`() {
        val workoutId = runBlocking { fixture.workouts.startWorkout(fixture.todayRoutineId) }
        val viewModel = WorkoutSessionViewModel(
            fixture.workouts, fixture.exercises, fixture.settings, RestTimerNotifier(context),
            SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to workoutId)),
        )
        compose.setContent {
            HealthTheme { WorkoutSessionScreen(onFinished = {}, onDiscarded = {}, viewModel = viewModel) }
        }
        waitFor { viewModel.uiState.value.workout != null }
        compose.waitForIdle()

        showKeyboard()

        assertThat(listBottom()).isWithin(1f).of((screenHeight - keyboard).toFloat())
    }

    /**
     * 바가 키보드 뒤에 남아 있어도(타이밍 때문에 접히기 전이거나 다른 화면의 하단 막대) 빈 칸이 생기면 안 된다.
     * 바의 높이는 키보드가 덮은 자리 안에서 쓰이고, 키보드가 없을 때만 목록 아래를 비운다.
     */
    @Test
    fun `a bottom bar that stays up does not leave a gap above the keyboard`() {
        val barHeight = 140 // dp
        compose.setContent {
            HealthTheme {
                AppFrame(bottomBar = {}) {
                    Scaffold(
                        bottomBar = { Box(Modifier.fillMaxWidth().height(barHeight.dp)) },
                    ) { padding ->
                        LazyColumn(modifier = Modifier.fillMaxSize().contentAboveKeyboard(padding)) {
                            items((0 until 60).toList()) { Text("줄 $it", modifier = Modifier.height(48.dp)) }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()

        hideKeyboard()
        val barPx = barHeight * 3
        // 키보드가 없으면 바와 시스템 내비게이션 막대 자리만 비운다.
        assertThat(listBottom()).isWithin(1f).of((screenHeight - navigationBar - barPx).toFloat())

        showKeyboard()
        assertThat(listBottom()).isWithin(1f).of((screenHeight - keyboard).toFloat())
    }
}
