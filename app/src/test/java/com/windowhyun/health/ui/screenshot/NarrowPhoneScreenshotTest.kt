package com.windowhyun.health.ui.screenshot

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.core.notification.RestTimerNotifier
import com.windowhyun.health.data.FakeSettingsRepository
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.ui.exercise.ExerciseDetailScreen
import com.windowhyun.health.ui.exercise.ExerciseDetailViewModel
import com.windowhyun.health.ui.gym.RoutineEditScreen
import com.windowhyun.health.ui.gym.RoutineEditViewModel
import com.windowhyun.health.ui.gym.RoutineListScreen
import com.windowhyun.health.ui.gym.RoutineListViewModel
import com.windowhyun.health.ui.gym.RoutineTemplateViewModel
import com.windowhyun.health.ui.navigation.Routes
import com.windowhyun.health.ui.session.WorkoutSessionScreen
import com.windowhyun.health.ui.session.WorkoutSessionViewModel
import com.windowhyun.health.ui.session.WorkoutSummaryScreen
import com.windowhyun.health.ui.session.WorkoutSummaryViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

/**
 * 가장 좁은 폰 폭(360dp)에서 헬스 화면이 어떻게 그려지는지 build/screenshots/narrow_*.png 로 남긴다. 눈으로 보는 용도다.
 *
 * 값은 일부러 길게("102.5kg") 잡았고, 글자 크기를 키운 판(1.3배)과 다크 모드 판을 함께 남긴다.
 * 팝업 메뉴와 대화상자는 별도 창이라 캡처에 담기지 않는다(그쪽은 WorkoutSessionScreenTest 등이 본다).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xxhdpi")
class NarrowPhoneScreenshotTest {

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

    private fun show(dark: Boolean, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                HealthTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Surface(color = MaterialTheme.colorScheme.background) { content() }
                }
            }
        }
    }

    // ----- 운동 진행 -----

    /** 세트 둘을 102.5kg 으로 끝내고, 워밍업 세트 하나와 90초 휴식 타이머가 있는 운동. */
    private fun session(name: String, dark: Boolean, fontScale: Float = 1f) {
        val workoutId = runBlocking {
            val id = fixture.workouts.startWorkout(fixture.todayRoutineId)
            val sets = fixture.db.workoutDao().getWorkoutDetail(id)!!.exercises.first().sets
            fixture.workouts.setCompleted(sets[0].id, 102.5, 12, true)
            fixture.workouts.setCompleted(sets[1].id, 102.5, 10, true)
            fixture.workouts.setSetType(sets[3].id, SetType.WARMUP)
            id
        }
        val viewModel = WorkoutSessionViewModel(
            fixture.workouts, fixture.exercises, fixture.settings, RestTimerNotifier(context),
            SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to workoutId)),
        )
        viewModel.startRestTimer(90)
        show(dark, fontScale) { WorkoutSessionScreen(onFinished = {}, onDiscarded = {}, viewModel = viewModel) }
        waitFor { viewModel.uiState.value.workout != null && viewModel.uiState.value.lastPerformance.isNotEmpty() }
        compose.saveScreenshot(name)
    }

    @Test fun `session narrow light`() = session("narrow_session_light", dark = false)
    @Test fun `session narrow dark`() = session("narrow_session_dark", dark = true)
    @Test fun `session narrow large font`() = session("narrow_session_font13", dark = false, fontScale = 1.3f)

    @Test
    fun `session with no exercises`() {
        val workoutId = runBlocking { fixture.workouts.startWorkout(null) }
        val viewModel = WorkoutSessionViewModel(
            fixture.workouts, fixture.exercises, fixture.settings, RestTimerNotifier(context),
            SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to workoutId)),
        )
        show(dark = false) { WorkoutSessionScreen(onFinished = {}, onDiscarded = {}, viewModel = viewModel) }
        waitFor { viewModel.uiState.value.workout != null }
        compose.saveScreenshot("narrow_session_empty")
    }

    // ----- 헬스 탭 · 루틴 편집 -----

    @Test
    fun `gym tab with a workout in progress`() {
        runBlocking { fixture.workouts.startWorkout(fixture.todayRoutineId) }
        val viewModel = RoutineListViewModel(fixture.routines, fixture.workouts)
        val template = RoutineTemplateViewModel(fixture.routines, fixture.exercises)
        show(dark = false) {
            RoutineListScreen(
                onCreateRoutine = {}, onEditRoutine = {}, onStartWorkout = {},
                viewModel = viewModel, templateViewModel = template,
            )
        }
        waitFor { !viewModel.uiState.value.loading && viewModel.uiState.value.activeWorkout != null }
        compose.saveScreenshot("narrow_gym_active")
    }

    @Test
    fun `routine editor with weekdays and steppers`() {
        val viewModel = RoutineEditViewModel(
            routineRepository = fixture.routines,
            exerciseRepository = fixture.exercises,
            settingsRepository = FakeSettingsRepository(),
            savedStateHandle = SavedStateHandle(mapOf(Routes.ARG_ROUTINE_ID to 0L)),
        )
        val exercises = runBlocking { fixture.exercises.observeExercises().first() }
        viewModel.setName("상체 루틴")
        viewModel.addExercise(exercises.first { it.name == "벤치프레스" })
        viewModel.addExercise(exercises.first { it.name == "바벨 로우" })
        viewModel.toggleDay(DayOfWeek.MONDAY)
        viewModel.toggleDay(DayOfWeek.THURSDAY)
        show(dark = false) { RoutineEditScreen(onDone = {}, viewModel = viewModel) }
        compose.waitForIdle()
        compose.saveScreenshot("narrow_routine_edit")
    }

    // ----- 요약 · 기록 -----

    private fun summary(name: String, dark: Boolean) {
        val viewModel = WorkoutSummaryViewModel(
            fixture.workouts, fixture.settings, SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to 1L)), appScope,
        )
        show(dark) { WorkoutSummaryScreen(onClose = {}, viewModel = viewModel) }
        waitFor { viewModel.uiState.value.workout != null }
        compose.saveScreenshot(name)
    }

    @Test fun `summary narrow light`() = summary("narrow_summary_light", dark = false)
    @Test fun `summary narrow dark`() = summary("narrow_summary_dark", dark = true)

    @Test
    fun `exercise detail with three stat cards`() {
        val viewModel = ExerciseDetailViewModel(
            fixture.workouts, fixture.exercises, fixture.settings,
            SavedStateHandle(mapOf(Routes.ARG_EXERCISE_ID to 3L)),
        )
        show(dark = false) { ExerciseDetailScreen(onBack = {}, onOpenWorkout = {}, viewModel = viewModel) }
        waitFor { !viewModel.uiState.value.loading }
        compose.saveScreenshot("narrow_exercise_detail")
    }
}
