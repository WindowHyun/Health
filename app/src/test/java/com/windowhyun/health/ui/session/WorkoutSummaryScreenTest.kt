package com.windowhyun.health.ui.session

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthAccentLight
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.ui.AppFrame
import com.windowhyun.health.ui.dispatchSystemInsets
import com.windowhyun.health.ui.navigation.Routes
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import com.windowhyun.health.ui.screenshot.waitFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
 * 운동 종료 요약: "완료" 가 아래에 고정되어 있고(긴 화면을 끝까지 내려가지 않아도 눌린다),
 * 화면에서 라임색을 쓰는 버튼은 그 하나뿐이다. 공유는 테두리 버튼이다.
 *
 * 화면 높이를 640dp 로 낮춰, 정리 카드 · 기록 · 메모가 한 화면에 다 들어가지 않는 상황으로 본다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xxhdpi")
class WorkoutSummaryScreenTest {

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

    /** [inAppFrame] 이면 실제 앱처럼 앱 틀 안에 놓는다(시스템 막대 자리를 틀이 먼저 비운다). */
    private fun show(onClose: () -> Unit = {}, inAppFrame: Boolean = false): WorkoutSummaryViewModel {
        val viewModel = WorkoutSummaryViewModel(
            fixture.workouts, fixture.settings, SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to 1L)), appScope,
        )
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                if (inAppFrame) {
                    AppFrame(bottomBar = {}) { WorkoutSummaryScreen(onClose = onClose, viewModel = viewModel) }
                } else {
                    WorkoutSummaryScreen(onClose = onClose, viewModel = viewModel)
                }
            }
        }
        waitFor { viewModel.uiState.value.workout != null }
        compose.waitForIdle()
        return viewModel
    }

    /** 버튼 안쪽(글자 왼쪽의 빈 곳)이 실제로 어떤 색으로 그려졌는지. 화면을 그대로 그려서 한 점을 읽는다. */
    private fun colorInside(text: String): Int {
        val bounds = compose.onNodeWithText(text).fetchSemanticsNode().boundsInWindow
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val inset = with(compose.density) { 6.dp.roundToPx() }
        return bitmap.getPixel((bounds.left + inset).toInt(), bounds.center.y.toInt())
    }

    private fun Int.isCloseTo(expected: Int, tolerance: Int = 3): Boolean {
        fun channel(color: Int, shift: Int) = (color shr shift) and 0xFF
        return listOf(16, 8, 0).all { kotlin.math.abs(channel(this, it) - channel(expected, it)) <= tolerance }
    }

    @Test
    fun `done is pinned at the bottom and visible without scrolling`() {
        show()

        compose.onNodeWithText("완료").assertIsDisplayed()
        // 예전 이름으로는 더 이상 남아 있지 않다. 기록은 종료할 때 이미 저장되어 있다.
        compose.onNodeWithText("저장하고 닫기").assertDoesNotExist()
    }

    @Test
    fun `done closes the screen`() {
        var closed = 0
        show(onClose = { closed++ })

        compose.onNodeWithText("완료").performClick()

        assertThat(closed).isEqualTo(1)
    }

    @Test
    fun `a memo typed before tapping done is kept`() {
        var closed = 0
        show(onClose = { closed++ })
        compose.onNode(hasScrollAction()).performScrollToNode(hasSetTextAction())

        compose.onNode(hasSetTextAction()).performTextInput("스쿼트 가벼웠음")
        compose.onNodeWithText("완료").performClick()

        assertThat(closed).isEqualTo(1)
        // 저장은 화면이 닫혀도 끝까지 가도록 앱 범위에서 하므로 잠시 기다린다.
        waitFor { runBlocking { fixture.workouts.getWorkout(1L)?.memo } == "스쿼트 가벼웠음" }
        assertThat(runBlocking { fixture.workouts.getWorkout(1L)?.memo }).isEqualTo("스쿼트 가벼웠음")
    }

    /**
     * 키보드가 올라오면 아래 고정 "완료" 막대는 접히고, 목록은 키보드 윗변까지 찬다(메모 입력이 가려지지 않는다).
     * 화면은 360x640dp(밀도 3)라 1080x1920px 이고, 키보드는 288dp = 864px 이다. 키보드를 닫으면 "완료" 가 돌아온다.
     */
    @Test
    fun `with the keyboard up done folds away and the list reaches the keyboard`() {
        show(inAppFrame = true)
        val screenHeight = 1920
        val keyboard = 864

        compose.dispatchSystemInsets(statusBarPx = 108, navigationBarPx = 72, keyboardPx = keyboard)

        compose.onNodeWithText("완료").assertDoesNotExist()
        val listBottom = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot.bottom
        assertThat(listBottom).isWithin(1f).of((screenHeight - keyboard).toFloat())

        compose.dispatchSystemInsets(statusBarPx = 108, navigationBarPx = 72, keyboardPx = 0)
        compose.onNodeWithText("완료").assertIsDisplayed()
    }

    @Test
    fun `done is the only accent button and share is an outlined one`() {
        show()

        val accent = HealthAccentLight.toArgb()
        assertThat(colorInside("완료").isCloseTo(accent)).isTrue()
        assertThat(colorInside("공유").isCloseTo(accent)).isFalse()
    }
}
