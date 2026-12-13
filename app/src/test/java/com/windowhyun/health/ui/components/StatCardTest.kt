package com.windowhyun.health.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.ui.isCutOffOrWrapped
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 종목 기록 · 러닝 요약처럼 세 칸을 나란히 놓는 [StatCard] 의 값이 360dp 폰에서도 한 줄로 읽히는지.
 * 글자 폭을 재야 하므로 실제 글꼴로 그리는 NATIVE 모드에서 돌린다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
class StatCardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** 화면 좌우 20dp, 칸 사이 16dp 인 세 칸. 한 칸의 폭은 약 96dp 다. */
    private fun showThree(values: List<String>, fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                HealthTheme(themeMode = ThemeMode.LIGHT) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        values.forEachIndexed { index, value ->
                            StatCard(label = "칸 ${index + 1}", value = value, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
            .action?.invoke(results)
        return results.first()
    }

    @Test
    fun `short values keep the normal size`() {
        showThree(listOf("8회", "80kg", "12"))

        listOf("8회", "80kg", "12").forEach { value ->
            assertThat(layoutOf(value).layoutInput.style.fontSize.value).isEqualTo(24f)
        }
    }

    @Test
    fun `long values shrink to a single line instead of wrapping or being cut off`() {
        val values = listOf("125.5kg", "12,450kg", "1,234,567kg")
        showThree(values)

        values.forEach { value ->
            val layout = layoutOf(value)
            assertThat(layout.lineCount).isEqualTo(1)
            assertThat(layout.isCutOffOrWrapped).isFalse()
        }
        // 가장 긴 값만 눈에 띄게 줄고, 그래도 읽을 수 있는 크기(14sp)보다 작아지지는 않는다.
        val longest = layoutOf("1,234,567kg").layoutInput.style.fontSize.value
        assertThat(longest).isLessThan(24f)
        assertThat(longest).isAtLeast(14f)
    }

    @Test
    fun `a larger system font size still keeps each value on one line`() {
        val values = listOf("125.5kg", "12,450kg", "8회")
        showThree(values, fontScale = 1.3f)

        values.forEach { value ->
            val layout = layoutOf(value)
            assertThat(layout.lineCount).isEqualTo(1)
            assertThat(layout.isCutOffOrWrapped).isFalse()
        }
    }
}
