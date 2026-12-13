package com.windowhyun.health.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.ui.isCutOffOrWrapped
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 휴식 타이머 바: 끝났을 때의 안내, 큰 글자 설정에서도 한 줄로 읽히는 버튼 이름, 키보드가 올라왔을 때의 작은 타이머.
 * 글자 폭을 재야 하므로 실제 글꼴로 그리는 NATIVE 모드에서 돌린다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
class RestTimerBarTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun running(remaining: Int = 75, paused: Boolean = false) =
        RestTimerState(visible = true, totalSeconds = 90, remainingSeconds = remaining, paused = paused)

    private fun showBar(
        state: RestTimerState,
        fontScale: Float = 1f,
        onAdjust: (Int) -> Unit = {},
        onTogglePause: () -> Unit = {},
        onSkip: () -> Unit = {},
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                HealthTheme {
                    RestTimerBar(state = state, onAdjust = onAdjust, onTogglePause = onTogglePause, onSkip = onSkip)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(results)
        return results.first()
    }

    // ----- 제목 -----

    @Test
    fun `the title says the rest is over once the time is up`() {
        assertThat(restLabel(running(remaining = 0))).isEqualTo("휴식 끝")
        // 일시정지 중에 0 이 되는 일은 없지만, 끝이 우선이다.
        assertThat(restLabel(running(remaining = 0, paused = true))).isEqualTo("휴식 끝")
    }

    @Test
    fun `the title says paused or just rest otherwise`() {
        assertThat(restLabel(running(paused = true))).isEqualTo("휴식 일시정지")
        assertThat(restLabel(running())).isEqualTo("휴식")
    }

    @Test
    fun `a finished timer shows the finished title on the bar`() {
        showBar(running(remaining = 0))

        compose.onNodeWithText("휴식 끝").assertIsDisplayed()
    }

    // ----- 버튼 -----

    @Test
    fun `every button name stays on one line at a large font size on a small phone`() {
        showBar(running(), fontScale = 1.3f)

        for (label in listOf("-10초", "+10초", "일시정지", "건너뛰기")) {
            compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
            val layout = layoutOf(label)
            assertThat(layout.lineCount).isEqualTo(1)
            assertThat(layout.isCutOffOrWrapped).isFalse()
        }
    }

    @Test
    fun `the buttons report what was pressed`() {
        val adjusted = mutableListOf<Int>()
        var paused = 0
        var skipped = 0
        showBar(running(), onAdjust = { adjusted += it }, onTogglePause = { paused++ }, onSkip = { skipped++ })

        compose.onNodeWithText("-10초").performClick()
        compose.onNodeWithText("+10초").performClick()
        compose.onNodeWithText("일시정지").performClick()
        compose.onNodeWithText("건너뛰기").performClick()

        assertThat(adjusted).containsExactly(-10, 10).inOrder()
        assertThat(paused).isEqualTo(1)
        assertThat(skipped).isEqualTo(1)
    }

    @Test
    fun `a paused timer offers to continue`() {
        showBar(running(paused = true))

        compose.onNodeWithText("계속").assertIsDisplayed()
        compose.onNodeWithText("휴식 일시정지").assertIsDisplayed()
    }

    // ----- 키보드가 올라왔을 때의 작은 타이머 -----

    private fun showChip(state: RestTimerState, onClick: () -> Unit = {}) {
        compose.setContent { HealthTheme { RestTimerChip(state = state, onClick = onClick) } }
        compose.waitForIdle()
    }

    @Test
    fun `the chip shows the time left`() {
        showChip(running(remaining = 83))

        compose.onNodeWithText("휴식 1:23").assertIsDisplayed()
    }

    @Test
    fun `the chip says when it is paused or over`() {
        showChip(running(remaining = 83, paused = true))
        compose.onNodeWithText("멈춤 1:23").assertIsDisplayed()
    }

    @Test
    fun `the chip says the rest is over at zero`() {
        showChip(running(remaining = 0))
        compose.onNodeWithText("휴식 끝").assertIsDisplayed()
    }

    @Test
    fun `pressing the chip reports the click`() {
        var clicks = 0
        showChip(running(), onClick = { clicks++ })

        compose.onNodeWithText("휴식 1:15").performClick()

        assertThat(clicks).isEqualTo(1)
    }
}
