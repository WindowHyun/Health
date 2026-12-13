package com.windowhyun.health.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.designsystem.theme.LargeMetricTextStyle
import com.windowhyun.health.domain.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 러닝 중에 보는 큰 숫자가 칸에 안 들어갈 때 잘리지 않고 줄어드는지.
 * 글자 폭을 재야 하므로 실제 글꼴로 그리는 NATIVE 모드에서 돌린다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
class FitTextTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val style = LargeMetricTextStyle.copy(fontSize = 28.sp, lineHeight = 32.sp)

    private fun show(width: Int, text: String, fontScale: Float = 1f, minFontSize: Float = 12f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                HealthTheme(themeMode = ThemeMode.LIGHT) {
                    Box(Modifier.width(width.dp)) { FitText(text = text, style = style, minFontSize = minFontSize.sp) }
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
    fun `text that already fits keeps its size`() {
        show(width = 300, text = "5'42\"")
        assertThat(layoutOf("5'42\"").layoutInput.style.fontSize.value).isEqualTo(28f)
    }

    @Test
    fun `a value too wide for its box shrinks instead of being cut off`() {
        // 28sp 에서 "10.52km" 는 약 122dp 가 필요하다. 360dp 폰의 세 칸 중 한 칸(약 107dp)에는 안 들어간다.
        show(width = 107, text = "10.52km")
        val layout = layoutOf("10.52km")
        assertThat(layout.layoutInput.style.fontSize.value).isLessThan(28f)
        assertThat(layout.hasVisualOverflow).isFalse()
        assertThat(layout.lineCount).isEqualTo(1)
    }

    @Test
    fun `a larger system font size shrinks it further`() {
        show(width = 160, text = "1:05:23", fontScale = 1f)
        val normal = layoutOf("1:05:23").layoutInput.style.fontSize.value
        show(width = 160, text = "1:05:23", fontScale = 1.5f)
        val large = layoutOf("1:05:23").layoutInput.style.fontSize.value
        assertThat(large).isLessThan(normal)
        assertThat(layoutOf("1:05:23").hasVisualOverflow).isFalse()
    }

    @Test
    fun `it stops at the minimum size`() {
        show(width = 20, text = "10.52km", minFontSize = 16f)
        assertThat(layoutOf("10.52km").layoutInput.style.fontSize.value).isAtLeast(16f)
    }
}
