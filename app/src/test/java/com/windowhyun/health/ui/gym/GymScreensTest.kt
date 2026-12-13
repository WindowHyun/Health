package com.windowhyun.health.ui.gym

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.data.FakeSettingsRepository
import com.windowhyun.health.ui.awaitUntil
import com.windowhyun.health.ui.navigation.Routes
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek

/**
 * 헬스 탭(루틴 목록)과 루틴 편집 화면.
 * 가장 좁은 폰 폭(360dp)에서 그려, 한 줄에 다 안 들어가는 구성이 잘리지 않는지 같이 본다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1400dp-xxhdpi")
class GymScreensTest {

    private companion object {
        /**
         * 비동기로 끝나는 일(DB 저장 · 화면 이동)을 기다리는 시간. Compose 테스트 시계로 기다려야 메인 루퍼가 계속 돌아
         * 코루틴 이어가기가 실행된다(Thread.sleep 으로만 기다리면 그 일이 영영 실행되지 않는다).
         */
        const val WAIT_MS = 5_000L
    }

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

    // ----- 헬스 탭 -----

    private fun showGymTab(onStartWorkout: (Long) -> Unit = {}): RoutineListViewModel {
        val vm = RoutineListViewModel(fixture.routines, fixture.workouts)
        val templateVm = RoutineTemplateViewModel(fixture.routines, fixture.exercises)
        compose.setContent {
            HealthTheme {
                RoutineListScreen(
                    onCreateRoutine = {},
                    onEditRoutine = {},
                    onStartWorkout = onStartWorkout,
                    viewModel = vm,
                    templateViewModel = templateVm,
                )
            }
        }
        compose.awaitUntil(WAIT_MS) { !vm.uiState.value.loading }
        compose.waitForIdle()
        return vm
    }

    @Test
    fun `with nothing in progress the quick start and the template buttons are offered`() {
        showGymTab()

        compose.onNodeWithText("루틴 없이 시작").assertIsDisplayed()
        compose.onNodeWithText("템플릿에서 추가").assertIsDisplayed()
        compose.onNodeWithText("진행 중인 운동").assertDoesNotExist()
    }

    @Test
    fun `with a workout in progress only resuming is offered and the reason starts are blocked is given`() {
        runBlocking { fixture.workouts.startWorkout(null) }
        showGymTab()

        compose.onNodeWithText("진행 중인 운동").assertIsDisplayed()
        compose.onNodeWithText("이어하기").assertIsDisplayed()
        compose.onNodeWithText("진행 중인 운동을 끝내야 새 운동을 시작할 수 있습니다.").assertIsDisplayed()
        // 눌러도 이어하기가 되는 "새로 시작" 버튼은 없다.
        compose.onNodeWithText("루틴 없이 시작").assertDoesNotExist()
        compose.onNodeWithText("템플릿에서 추가").assertIsDisplayed()
    }

    @Test
    fun `resuming goes to the workout that is in progress`() {
        val activeId = runBlocking { fixture.workouts.startWorkout(null) }
        val opened = mutableListOf<Long>()
        showGymTab(onStartWorkout = { opened += it })

        compose.onNodeWithText("이어하기").performClick()
        compose.awaitUntil(WAIT_MS) { opened.isNotEmpty() }
        compose.waitForIdle()

        assertThat(opened).containsExactly(activeId)
    }

    @Test
    fun `quick start opens a new workout`() {
        val opened = mutableListOf<Long>()
        showGymTab(onStartWorkout = { opened += it })

        compose.onNodeWithText("루틴 없이 시작").performClick()
        compose.awaitUntil(WAIT_MS) { opened.isNotEmpty() }
        compose.waitForIdle()

        assertThat(opened).hasSize(1)
        val stored = runBlocking { fixture.workouts.getWorkout(opened.single()) }
        assertThat(stored?.isActive).isTrue()
    }

    @Test
    fun `routine cards count exercises with the same word the session uses`() {
        showGymTab()

        // 시드 루틴 셋은 모두 종목 둘, 세트 여덟.
        assertThat(compose.onAllNodesWithText("종목 2개 · 8세트").fetchSemanticsNodes()).hasSize(3)
        compose.onNodeWithText("운동 2개 · 8세트").assertDoesNotExist()
    }

    // ----- 루틴 편집 -----

    private fun showEditor(): RoutineEditViewModel {
        val vm = RoutineEditViewModel(
            routineRepository = fixture.routines,
            exerciseRepository = fixture.exercises,
            settingsRepository = FakeSettingsRepository(),
            savedStateHandle = SavedStateHandle(mapOf(Routes.ARG_ROUTINE_ID to 0L)),
        )
        compose.setContent { HealthTheme { RoutineEditScreen(onDone = {}, viewModel = vm) } }
        compose.waitForIdle()
        return vm
    }

    private fun benchPress() = runBlocking { fixture.exercises.observeExercises().first().first { it.name == "벤치프레스" } }

    @Test
    fun `saving an empty routine says what is missing instead of doing nothing`() {
        val vm = showEditor()
        compose.onNodeWithText("루틴 이름을 입력해 주세요.").assertDoesNotExist()

        compose.onNodeWithText("저장").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("루틴 이름을 입력해 주세요.").assertIsDisplayed()
        compose.onNodeWithText("종목을 하나 이상 추가해 주세요.").assertIsDisplayed()
        assertThat(vm.uiState.value.saved).isFalse()
    }

    @Test
    fun `the name error goes away once a name is typed`() {
        showEditor()
        compose.onNodeWithText("저장").performClick()
        compose.onNodeWithText("루틴 이름을 입력해 주세요.").assertIsDisplayed()

        // 이 화면에서 글자를 받는 칸은 루틴 이름 하나뿐이다.
        compose.onNode(hasSetTextAction()).performTextInput("상체")
        compose.waitForIdle()

        compose.onNodeWithText("루틴 이름을 입력해 주세요.").assertDoesNotExist()
        // 종목은 아직 없다.
        compose.onNodeWithText("종목을 하나 이상 추가해 주세요.").assertIsDisplayed()
    }

    @Test
    fun `a complete routine is saved`() {
        val vm = showEditor()
        vm.setName("상체")
        vm.addExercise(benchPress())
        compose.waitForIdle()

        compose.onNodeWithText("저장").performClick()
        compose.awaitUntil(WAIT_MS) { vm.uiState.value.saved }

        assertThat(vm.uiState.value.saved).isTrue()
        assertThat(runBlocking { fixture.routines.observeRoutines().first().map { it.name } }).contains("상체")
    }

    @Test
    fun `all seven weekdays fit on a small phone and can be toggled`() {
        val vm = showEditor()

        for (day in listOf("월", "화", "수", "목", "금", "토", "일")) {
            compose.onNodeWithText(day).assertIsDisplayed()
        }
        compose.onNodeWithText("일").assertIsOff()

        compose.onNodeWithText("일").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("일").assertIsOn()
        assertThat(vm.uiState.value.scheduledDays).containsExactly(DayOfWeek.SUNDAY)
    }

    @Test
    fun `each weekday is at least 44dp wide and tall on a 360dp phone`() {
        showEditor()

        for (day in listOf("월", "화", "수", "목", "금", "토", "일")) {
            val bounds = compose.onNodeWithText(day).getUnclippedBoundsInRoot()
            assertThat(bounds.width.value).isAtLeast(44f)
            assertThat(bounds.height.value).isAtLeast(44f)
        }
    }

    @Test
    fun `the stepper shows its value between the minus and plus buttons`() {
        val vm = showEditor()
        vm.addExercise(benchPress())
        compose.waitForIdle()
        val before = vm.uiState.value.items.single().defaultSets

        compose.onNodeWithText("$before").assertIsDisplayed()
        compose.onNodeWithContentDescription("세트 늘리기").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("${before + 1}").assertIsDisplayed()
        assertThat(vm.uiState.value.items.single().defaultSets).isEqualTo(before + 1)
    }

    @Test
    fun `an exercise that uses the app default rest says so and shows that value`() {
        val vm = showEditor()
        vm.addExercise(benchPress())
        compose.waitForIdle()

        compose.onNodeWithText("앱 기본값").assertIsDisplayed()
        compose.onNodeWithText("휴식 시간").assertIsDisplayed()
        compose.onNodeWithText("휴식시간").assertDoesNotExist()
    }

    @Test
    fun `the exercise menu removes the exercise`() {
        val vm = showEditor()
        vm.addExercise(benchPress())
        compose.waitForIdle()

        compose.onNodeWithContentDescription("벤치프레스 메뉴").performClick()
        compose.onNodeWithText("종목 빼기").performClick()
        compose.waitForIdle()

        assertThat(vm.uiState.value.items).isEmpty()
    }

    @Test
    fun `exercises are called exercises in the editor`() {
        showEditor()

        compose.onNodeWithText("종목 0개").assertIsDisplayed()
        compose.onNodeWithText("종목 추가").assertIsDisplayed()
        compose.onNodeWithText("운동 추가").assertDoesNotExist()
    }
}
