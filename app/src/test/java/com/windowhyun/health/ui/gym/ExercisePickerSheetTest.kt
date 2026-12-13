package com.windowhyun.health.ui.gym

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.domain.model.Exercise
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 종목 선택 시트: "종목"이라는 말, 검색어 지우기, 직접 만든 뒤에도 시트가 열려 있는지.
 *
 * 하단 시트는 Robolectric 기본(LEGACY) 그래픽 모드에서는 눌러도 반응이 안 가므로(터치가 시트 안으로 전달되지 않는다)
 * 실제 그리기 모드(NATIVE)로 돌린다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h1000dp-xxhdpi")
class ExercisePickerSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val bench = Exercise(id = 1, name = "벤치프레스", category = ExerciseCategory.BARBELL, bodyPart = BodyPart.CHEST)
    private val squat = Exercise(id = 2, name = "스쿼트", category = ExerciseCategory.BARBELL, bodyPart = BodyPart.LEG)

    private data class Created(val name: String)

    private fun show(
        onCreate: (Created) -> Unit = {},
        onDismiss: () -> Unit = {},
        addedCounts: Map<Long, Int> = emptyMap(),
    ) {
        compose.setContent {
            HealthTheme {
                ExercisePickerSheet(
                    exercises = listOf(bench, squat),
                    onPick = {},
                    onCreate = { name, _, _, _ -> onCreate(Created(name)) },
                    onDismiss = onDismiss,
                    addedCounts = addedCounts,
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the sheet calls them exercises not workouts`() {
        show()

        compose.onNodeWithText("종목 추가").assertIsDisplayed()
        compose.onNodeWithText("종목 검색").assertIsDisplayed()
        compose.onNodeWithText("목록에 없는 종목 직접 추가").assertIsDisplayed()
        compose.onNodeWithText("운동 추가").assertDoesNotExist()
    }

    @Test
    fun `the added counter is a statement`() {
        show(addedCounts = mapOf(1L to 1))

        compose.onNodeWithText("1개 담음 · 계속 골라서 더 담을 수 있습니다").assertIsDisplayed()
    }

    @Test
    fun `typing a search shows a clear button that empties the search`() {
        show()
        compose.onNodeWithText("검색어 지우기").assertDoesNotExist()

        compose.onAllNodes(hasSetTextAction())[0].performTextInput("벤치")
        compose.waitForIdle()
        compose.onNodeWithText("스쿼트").assertDoesNotExist()
        compose.onNode(hasContentDescription("검색어 지우기")).performClick()
        compose.waitForIdle()

        // 지우면 전체 목록이 돌아온다.
        compose.onNodeWithText("스쿼트").assertIsDisplayed()
        compose.onNode(hasContentDescription("검색어 지우기")).assertDoesNotExist()
    }

    @Test
    fun `creating an exercise adds it but keeps the sheet open for more`() {
        val created = mutableListOf<Created>()
        var dismissed = 0
        show(onCreate = { created += it }, onDismiss = { dismissed++ })

        compose.onNodeWithText("목록에 없는 종목 직접 추가").performClick()
        compose.onNodeWithText("새 종목 이름").assertIsDisplayed()
        // 검색칸 다음에 새 종목 이름 칸이 있다.
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("케이블 컬")
        compose.onNodeWithText("만들고 담기").performClick()
        compose.waitForIdle()

        assertThat(created).containsExactly(Created("케이블 컬"))
        assertThat(dismissed).isEqualTo(0)
        // 만들기 양식은 접히고 다시 "직접 추가"를 누를 수 있다.
        compose.onNodeWithText("목록에 없는 종목 직접 추가").assertIsDisplayed()
    }
}
