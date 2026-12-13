package com.windowhyun.health.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.windowhyun.health.ui.isCutOffOrWrapped
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.ceil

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

    /** 테스트 도중에 바꿀 수 있는 글자 크기 설정과 칸의 폭. setContent 는 테스트마다 한 번만 부를 수 있다. */
    private val fontScale = mutableFloatStateOf(1f)
    private val boxWidth = mutableIntStateOf(0)

    private fun show(width: Int, text: String, minFontSize: Float = 12f, fontSize: Float = 28f) {
        boxWidth.intValue = width
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale.floatValue)) {
                HealthTheme(themeMode = ThemeMode.LIGHT) {
                    Box(Modifier.width(boxWidth.intValue.dp)) { FitText(text = text, style = style.copy(fontSize = fontSize.sp, lineHeight = (fontSize + 4).sp), minFontSize = minFontSize.sp) }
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
        assertThat(layout.isCutOffOrWrapped).isFalse()
        assertThat(layout.lineCount).isEqualTo(1)
    }

    /**
     * 안드로이드 14 이후의 글자 크기 설정은 큰 글자일수록 덜 커진다(28sp 는 1.5배 설정에서 4% 정도, 14sp 는 55%).
     * 그래서 글자 크기 설정이 효과를 내는 14sp 로 확인한다.
     */
    @Test
    fun `a larger system font size shrinks it further`() {
        // 글자 폭은 글꼴에 따라 달라서 숫자로 짐작하지 않고 재서 쓴다. 먼저 넉넉한 칸에서 글자의 폭을 잰 뒤,
        // 기본 설정에서는 들어가고(1.2배 여유) 1.5배 설정에서는 안 들어가는 폭으로 칸을 줄인다.
        show(width = 400, text = "1:05:23", fontSize = 14f, minFontSize = 8f)
        val naturalDp = layoutOf("1:05:23").size.width / compose.density.density
        boxWidth.intValue = ceil(naturalDp * 1.2f).toInt()
        compose.waitForIdle()
        val normal = layoutOf("1:05:23").layoutInput.style.fontSize.value
        assertThat(normal).isEqualTo(14f)

        fontScale.floatValue = 1.5f
        compose.waitForIdle()
        val large = layoutOf("1:05:23").layoutInput.style.fontSize.value

        assertThat(large).isLessThan(normal)
        assertThat(layoutOf("1:05:23").isCutOffOrWrapped).isFalse()
    }

    @Test
    fun `it stops at the minimum size`() {
        show(width = 20, text = "10.52km", minFontSize = 16f)
        val layout = layoutOf("10.52km")
        assertThat(layout.layoutInput.style.fontSize.value).isAtLeast(16f)
        // 더는 줄일 수 없을 때 잘린다는 것을 확인하는 대조군이다. 이게 false 면 위의 "안 잘린다" 검사들이 아무것도 못 잡는다.
        assertThat(layout.isCutOffOrWrapped).isTrue()
    }
}
