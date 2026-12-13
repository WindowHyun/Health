package com.windowhyun.health.ui.session

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.notification.RestTimerNotifier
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
 * 운동 진행 화면: 뒤로 가기 선택, 종목 메뉴, 빈 화면 안내, 휴식 타이머 바.
 * 세로로 길게 잡아(1800dp) 목록 아래쪽 종목도 처음부터 그려지게 한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h1800dp-xxhdpi")
class WorkoutSessionScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var fixture: ScreenshotFixture

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fixture = ScreenshotFixture(context)
        fixture.seed()
    }

    @After
    fun tearDown() = fixture.close()

    private fun viewModel(workoutId: Long) = WorkoutSessionViewModel(
        fixture.workouts, fixture.exercises, fixture.settings, RestTimerNotifier(context),
        SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to workoutId)),
    )

    private fun show(
        workoutId: Long,
        onFinished: (Long) -> Unit = {},
        onDiscarded: () -> Unit = {},
        onLeave: () -> Unit = {},
    ): WorkoutSessionViewModel {
        val vm = viewModel(workoutId)
        compose.setContent {
            HealthTheme {
                WorkoutSessionScreen(onFinished = onFinished, onDiscarded = onDiscarded, onLeave = onLeave, viewModel = vm)
            }
        }
        waitFor { vm.uiState.value.workout != null }
        compose.waitForIdle()
        return vm
    }

    private fun routineWorkout() = runBlocking { fixture.workouts.startWorkout(fixture.todayRoutineId) }

    private fun emptyWorkout() = runBlocking { fixture.workouts.startWorkout(null) }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    /** 선택창 안의 버튼. 위쪽 막대에도 같은 이름("운동 종료")의 버튼이 있어서 창 안으로 좁힌다. */
    private fun dialogButton(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    // ----- 뒤로 가기 -----

    @Test
    fun `back asks what to do instead of finishing`() {
        var finished = 0
        show(routineWorkout(), onFinished = { finished++ })

        pressBack()

        compose.onNodeWithText("운동에서 나갈까요?").assertIsDisplayed()
        dialogButton("계속하기").assertIsDisplayed()
        dialogButton("나중에 이어하기").assertIsDisplayed()
        dialogButton("운동 종료").assertIsDisplayed()
        assertThat(finished).isEqualTo(0)
    }

    @Test
    fun `leaving for later goes back and keeps the workout going`() {
        var left = 0
        var finished = 0
        val id = routineWorkout()
        show(id, onFinished = { finished++ }, onLeave = { left++ })

        pressBack()
        dialogButton("나중에 이어하기").performClick()
        compose.waitForIdle()

        assertThat(left).isEqualTo(1)
        assertThat(finished).isEqualTo(0)
        // 끝내지 않았으니 기록은 진행 중 그대로다.
        val stored = runBlocking { fixture.workouts.getWorkout(id) }
        assertThat(stored).isNotNull()
        assertThat(stored!!.isActive).isTrue()
    }

    @Test
    fun `continuing just closes the choice`() {
        var left = 0
        show(routineWorkout(), onLeave = { left++ })

        pressBack()
        dialogButton("계속하기").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("운동에서 나갈까요?").assertDoesNotExist()
        assertThat(left).isEqualTo(0)
    }

    @Test
    fun `finishing from the choice still asks to confirm`() {
        var finished = 0
        show(routineWorkout(), onFinished = { finished++ })

        pressBack()
        dialogButton("운동 종료").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("운동을 종료할까요?").assertIsDisplayed()
        assertThat(finished).isEqualTo(0)
    }

    // ----- 종목 메뉴 -----

    @Test
    fun `an exercise menu offers removing it and an untouched exercise goes without asking`() {
        val vm = show(routineWorkout())

        compose.onNodeWithContentDescription("벤치프레스 메뉴").performClick()
        compose.onNodeWithText("종목 빼기").performClick()
        compose.waitForIdle()
        waitFor { vm.uiState.value.workout?.exercises?.none { it.exercise.name == "벤치프레스" } == true }

        assertThat(vm.uiState.value.workout!!.exercises.map { it.exercise.name }).doesNotContain("벤치프레스")
        compose.onNodeWithText("종목을 뺄까요?").assertDoesNotExist()
    }

    @Test
    fun `the first exercise has nothing before it to link with`() {
        show(routineWorkout())

        compose.onNodeWithContentDescription("벤치프레스 메뉴").performClick()

        compose.onNodeWithText("종목 빼기").assertIsDisplayed()
        compose.onNodeWithText("앞 종목과 슈퍼셋으로 묶기").assertDoesNotExist()
    }

    @Test
    fun `the second exercise can be linked with the one before it`() {
        val vm = show(routineWorkout())

        compose.onNodeWithContentDescription("바벨 로우 메뉴").performClick()
        compose.onNodeWithText("앞 종목과 슈퍼셋으로 묶기").assertIsDisplayed()
        compose.onNodeWithText("앞 종목과 슈퍼셋으로 묶기").performClick()
        compose.waitForIdle()
        waitFor { vm.uiState.value.workout?.exercises?.any { it.supersetGroup != 0 } == true }

        // 묶은 뒤에는 "빼기"로 바뀐다.
        compose.onNodeWithContentDescription("바벨 로우 메뉴").performClick()
        compose.onNodeWithText("슈퍼셋에서 빼기").assertIsDisplayed()
    }

    // ----- 빈 화면 -----

    @Test
    fun `an empty workout says what to do next`() {
        show(emptyWorkout())

        compose.onNodeWithText("아직 담은 종목이 없습니다").assertIsDisplayed()
        compose.onNodeWithText("종목을 추가하면 세트를 기록할 수 있습니다.").assertIsDisplayed()
        compose.onNodeWithText("종목 추가").assertIsDisplayed()
    }

    @Test
    fun `a workout with exercises does not show the empty message`() {
        show(routineWorkout())

        compose.onNodeWithText("아직 담은 종목이 없습니다").assertDoesNotExist()
        compose.onNodeWithText("종목 추가").assertIsDisplayed()
    }

    // ----- 휴식 타이머 -----

    @Test
    fun `a running rest timer shows its bar with the skip button`() {
        val vm = show(routineWorkout())

        vm.startRestTimer(90)
        waitFor { vm.restTimer.value.visible }
        compose.waitForIdle()

        compose.onNodeWithText("건너뛰기").assertIsDisplayed()
        compose.onNodeWithText("휴식").assertIsDisplayed()
    }
}
