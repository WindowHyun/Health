package com.windowhyun.health.ui.share

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 헬스 정리 카드의 글자.
 * 공유한 그림은 앱 밖에서 읽히므로 "운동"(한 번의 운동 전체)과 "종목"(벤치프레스 같은 하나하나)을 섞지 않는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h900dp-xxhdpi")
class WorkoutShareCardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun data(exerciseCount: Int, hidden: Int) = WorkoutCardData(
        title = "하체 데이",
        date = "2026.12.12 토",
        durationText = "1:08:00",
        volumeText = "6,400kg",
        totalSets = 8,
        exerciseCount = exerciseCount,
        exercises = listOf(CardExercise("스쿼트", "100kg × 8"), CardExercise("바벨 로우", "100kg × 8")),
        hiddenExerciseCount = hidden,
        personalRecordCount = 0,
    )

    @Test
    fun `stat label and overflow line call exercises jongmok`() {
        compose.setContent { HealthTheme { WorkoutShareCard(data(exerciseCount = 6, hidden = 2)) } }

        compose.onNodeWithText("종목").assertIsDisplayed()
        compose.onNodeWithText("6개").assertIsDisplayed()
        compose.onNodeWithText("외 2개 종목").assertIsDisplayed()

        // 카드에서 "운동"만 따로 적힌 곳(예전 통계 칸 이름)이나 "외 N개 운동"이 남아 있으면 안 된다.
        compose.onNodeWithText("운동").assertDoesNotExist()
        compose.onNodeWithText("외 2개 운동").assertDoesNotExist()
    }

    @Test
    fun `duration label still says undong sigan`() {
        compose.setContent { HealthTheme { WorkoutShareCard(data(exerciseCount = 2, hidden = 0)) } }

        // "운동 시간"의 "운동"은 운동 전체를 가리키므로 그대로 둔다.
        compose.onNodeWithText("운동 시간").assertIsDisplayed()
    }
}
