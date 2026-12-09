package com.windowhyun.health.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.domain.model.WorkoutSet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 세트 입력 줄. 폭이 좁은 폰에서 "102.5" 같은 중량이 잘려 보이지 않아야 한다.
 * (예전에는 칸 안의 "kg" 와 여백이 폭을 먹어 숫자 자리가 30dp 안팎으로 줄었다.)
 *
 * 실제 운동 화면처럼 좌우 20dp 여백 안에 놓고 잰다. 여백 없이 재면 칸이 실제보다 40dp 넓게 나와
 * 320dp 폰 + 글자 130% 에서 "102.5" 가 14sp 로도 넘치던 것을 놓친다.
 *
 * 글자 폭을 재는 검사라서 실제 글꼴이 필요하다. Robolectric 기본(LEGACY) 모드는 글자 폭을
 * "글자 수 × 1px" 로 흉내 내서 어떤 글자도 칸에 들어가는 것으로 나오므로 NATIVE 모드로 돌린다.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h700dp-xxhdpi")
class SetRowFieldsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(weightKg: Double, reps: Int = 8, fontScale: Float = 1f) {
        compose.setContent {
            HealthTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    SetRow(
                        set = WorkoutSet(id = 1, setNumber = 1, weightKg = weightKg, reps = reps, completed = false),
                        weightUnit = WeightUnit.KG,
                        onValuesChange = { _, _, _ -> },
                        onToggleCompleted = { _, _, _ -> },
                        onRemove = {},
                        // 운동 화면 목록의 좌우 여백(WorkoutSessionScreen 의 contentPadding)과 같다.
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** 입력칸이 실제로 그린 글자 배치를 꺼낸다. */
    private fun layoutOf(label: String): TextLayoutResult {
        val node = compose.onNode(hasContentDescription(label) and hasSetTextAction()).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action) { "$label 에 글자 배치 정보가 없다" }
        action(results)
        return results.first()
    }

    /**
     * 글자가 칸의 안쪽(칸 폭 − 좌우 여백 8dp 씩)에 다 들어가는지 본다.
     * 한 줄 입력칸은 글자를 폭 제한 없이 배치한 뒤 잘라서 보여 주므로 `didOverflowWidth` 로는 알 수 없고,
     * 글자의 자연스러운 폭을 칸 폭과 직접 비교해야 한다.
     */
    private fun assertTextFitsInField(label: String) {
        val node = compose.onNode(hasContentDescription(label) and hasSetTextAction()).fetchSemanticsNode()
        val padding = with(node.layoutInfo.density) { 8.dp.toPx() } * 2
        val available = node.size.width - padding
        val textWidth = layoutOf(label).multiParagraph.maxIntrinsicWidth
        assertWithMessage("$label: 글자 폭 ${textWidth}px 이 칸 안쪽 ${available}px 보다 넓다(잘려 보인다)")
            .that(textWidth)
            .isAtMost(available)
    }

    @Test
    fun `a five character weight is shown whole`() {
        show(weightKg = 102.5)
        assertThat(layoutOf("1세트 중량(kg)").layoutInput.text.text).isEqualTo("102.5")
        assertTextFitsInField("1세트 중량(kg)")
    }

    @Test
    fun `the weight is still whole with large text on a 320dp phone`() {
        show(weightKg = 102.5, fontScale = 1.3f)

        assertTextFitsInField("1세트 중량(kg)")
    }

    @Test
    fun `the weight shrinks to fit when even the smallest step overflows`() {
        // 320dp 폰 + 글자 150% 에서는 12sp 단계로도 "102.5" 가 넘친다. 폭에 맞춰 더 줄어야 한다.
        show(weightKg = 102.5, fontScale = 1.5f)
        val layout = layoutOf("1세트 중량(kg)")

        assertTextFitsInField("1세트 중량(kg)")
        assertThat(layout.layoutInput.style.fontSize.value).isLessThan(12f)
    }

    @Test
    fun `a six character weight steps the font down instead of cutting it`() {
        show(weightKg = 1000.5)
        val layout = layoutOf("1세트 중량(kg)")

        assertThat(layout.layoutInput.text.text).isEqualTo("1000.5")
        assertTextFitsInField("1세트 중량(kg)")
        // 큰 글자로 두지 않고 줄였지만, 가장 작은 단계(12sp)보다 작아지지는 않는다.
        assertThat(layout.layoutInput.style.fontSize.value).isLessThan(22f)
        assertThat(layout.layoutInput.style.fontSize.value).isAtLeast(12f)
    }

    // 320dp 폰은 횟수 칸 안쪽이 24dp 뿐이라 두 자리("12")도 22sp 로는 안 들어가 한 단계 줄어든다.
    // 아래 둘은 흔한 폭(360dp)에서 짧은 숫자가 가장 큰 글자로 남는지를 본다.
    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun `a short weight keeps the biggest size`() {
        show(weightKg = 60.0)

        assertThat(layoutOf("1세트 중량(kg)").layoutInput.style.fontSize.value).isEqualTo(22f)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun `reps keep the biggest size too`() {
        show(weightKg = 60.0, reps = 12)

        assertThat(layoutOf("1세트 횟수").layoutInput.style.fontSize.value).isEqualTo(22f)
    }

    @Test
    fun `reps are whole on a 320dp phone with large text`() {
        show(weightKg = 60.0, reps = 12, fontScale = 1.3f)

        assertTextFitsInField("1세트 횟수")
    }

    @Test
    fun `the delete button is at least 48dp`() {
        show(weightKg = 60.0)

        compose.onNodeWithContentDescription("세트 삭제").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }
}
