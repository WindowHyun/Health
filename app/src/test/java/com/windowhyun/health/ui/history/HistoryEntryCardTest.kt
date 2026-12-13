package com.windowhyun.health.ui.history

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.domain.model.AppSettings
import com.windowhyun.health.domain.model.Exercise
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.model.WorkoutExerciseRecord
import com.windowhyun.health.domain.model.WorkoutSet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * 기록 목록의 헬스 카드.
 * "운동"은 한 번의 운동 전체, "종목"은 벤치프레스 같은 하나하나다. 루틴 카드와 같은 "종목 N개"로 적는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-xxhdpi")
class HistoryEntryCardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun record(name: String, sets: Int) = WorkoutExerciseRecord(
        exercise = Exercise(0, name, ExerciseCategory.BARBELL, BodyPart.LEG),
        orderIndex = 0,
        sets = (1..sets).map { WorkoutSet(setNumber = it, weightKg = 100.0, reps = 8, completed = true) },
    )

    @Test
    fun `gym entry counts exercises as jongmok so undong keeps meaning the whole session`() {
        val workout = Workout(
            id = 1,
            routineName = "하체 데이",
            date = LocalDate.of(2026, 12, 12),
            startTime = 0,
            endTime = 1,
            durationSeconds = 4_080,
            exercises = listOf(record("스쿼트", 4), record("바벨 로우", 4)),
        )

        compose.setContent {
            HealthTheme {
                HistoryEntryCard(HistoryEntry.Gym(workout), AppSettings(), onOpenWorkout = {}, onOpenRun = {})
            }
        }

        compose.onNodeWithText("종목 2개 · 8세트", substring = true).assertIsDisplayed()
        // 예전에는 "2개 운동"이라 운동 전체와 종목이 둘 다 "운동"으로 불렸다.
        compose.onNodeWithText("개 운동", substring = true).assertDoesNotExist()
    }
}
