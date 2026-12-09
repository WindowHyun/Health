package com.windowhyun.health.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 휴식 타이머의 버튼 네 개. 평소에는 한 줄이고, 글자를 키워 두면 네 칸이 모자라
 * "일시정/지" 처럼 단어가 갈라지므로 두 줄(2×2)로 나눈다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class RestTimerBarLayoutTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(fontScale: Float) {
        compose.setContent {
            HealthTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    RestTimerBar(
                        state = RestTimerState(visible = true, totalSeconds = 90, remainingSeconds = 75),
                        onAdjust = {},
                        onTogglePause = {},
                        onSkip = {},
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun top(label: String) = compose.onNodeWithText(label).getUnclippedBoundsInRoot().top

    @Test
    fun `normal text keeps the four buttons on one row`() {
        show(fontScale = 1f)

        val tops = listOf("-10초", "+10초", "일시정지", "건너뛰기").map(::top).toSet()
        assertThat(tops).hasSize(1)
    }

    @Test
    fun `large text puts the buttons on two rows of two`() {
        show(fontScale = 1.3f)

        assertThat(top("-10초")).isEqualTo(top("+10초"))
        assertThat(top("일시정지")).isEqualTo(top("건너뛰기"))
        assertThat(top("일시정지")).isGreaterThan(top("-10초"))
    }
}
