package com.windowhyun.health.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 설정의 켜고 끄기 줄. 예전에는 스위치(작은 영역)만 눌렸고, 화면 읽기 도구에는
 * 제목과 스위치가 따로 읽혔다. 이제 줄 전체가 하나의 스위치다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class SwitchRowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(initial: Boolean = false, onChange: (Boolean) -> Unit = {}) {
        compose.setContent {
            HealthTheme {
                var checked by remember { mutableStateOf(initial) }
                SwitchRow(
                    title = "진동",
                    subtitle = "세트를 끝내거나 휴식이 끝나면 진동으로 알려 줍니다.",
                    checked = checked,
                    onCheckedChange = {
                        checked = it
                        onChange(it)
                    },
                )
            }
        }
    }

    @Test
    fun `the whole row is one switch`() {
        show()
        // 스위치와 줄이 따로 눌리는 두 개가 아니라 하나여야 한다.
        compose.onAllNodes(isToggleable()).assertCountEquals(1)
        compose.onNode(isToggleable())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
    }

    @Test
    fun `tapping the title flips the switch`() {
        var last: Boolean? = null
        show(onChange = { last = it })
        compose.onNode(isToggleable()).assertIsOff()

        compose.onNodeWithText("진동").performClick()

        compose.onNode(isToggleable()).assertIsOn()
        assertThat(last).isTrue()
    }

    @Test
    fun `the row is at least 48dp tall`() {
        show()
        compose.onNode(isToggleable()).assertHeightIsAtLeast(48.dp)
    }
}
