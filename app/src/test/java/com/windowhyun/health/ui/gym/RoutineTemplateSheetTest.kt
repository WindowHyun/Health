package com.windowhyun.health.ui.gym

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 템플릿을 누르면 바로 만들지 않고 미리보기를 거쳐 "취소 / 루틴 만들기"로 고르는지. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h1000dp-xxhdpi")
class RoutineTemplateSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ppl = RoutineTemplates.all.first { it.id == "ppl" }

    private val picked = mutableListOf<RoutineTemplates.Template>()
    private var dismissed = 0

    private fun show() {
        compose.setContent {
            HealthTheme {
                RoutineTemplateSheet(onPick = { picked += it }, onDismiss = { dismissed++ })
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `tapping a template shows a preview and creates nothing yet`() {
        show()

        compose.onNodeWithText(ppl.title).performClick()
        compose.waitForIdle()

        assertThat(picked).isEmpty()
        compose.onNodeWithText("루틴 ${ppl.days.size}개가 만들어집니다.").assertIsDisplayed()
        compose.onNodeWithText(ppl.days.first().routineName).assertIsDisplayed()
        // 첫 루틴의 첫 종목 이름이 미리보기에 보인다.
        compose.onNodeWithText(ppl.days.first().exercises.first().first).assertIsDisplayed()
        compose.onNodeWithText("취소").assertIsDisplayed()
        compose.onNodeWithText("루틴 만들기").assertIsDisplayed()
    }

    @Test
    fun `confirming creates the routines once`() {
        show()
        compose.onNodeWithText(ppl.title).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("루틴 만들기").performClick()
        compose.waitForIdle()
        // 결과가 나오기 전에 한 번 더 눌러도 두 번 만들지 않는다.
        compose.onNodeWithText("루틴 만들기").performClick()
        compose.waitForIdle()

        assertThat(picked).containsExactly(ppl)
    }

    @Test
    fun `cancel goes back to the list without creating anything`() {
        show()
        compose.onNodeWithText(ppl.title).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("취소").performClick()
        compose.waitForIdle()

        assertThat(picked).isEmpty()
        assertThat(dismissed).isEqualTo(0)
        compose.onNodeWithText("루틴 템플릿").assertIsDisplayed()
        compose.onNodeWithText(ppl.title).assertIsDisplayed()
    }

    @Test
    fun `the sheet can be closed with the close button`() {
        show()
        compose.onNodeWithText("닫기").performClick()
        compose.waitForIdle()
        assertThat(dismissed).isEqualTo(1)
    }
}
