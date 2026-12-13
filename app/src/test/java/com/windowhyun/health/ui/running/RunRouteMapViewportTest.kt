package com.windowhyun.health.ui.running

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.domain.model.RunPoint
import com.windowhyun.health.domain.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 러닝 중 지도가 기억하는 "보던 자리"와, 지도 키가 없을 때의 안내.
 *
 * 네이버 지도 SDK 는 네이티브 라이브러리를 써서 Robolectric(JVM)에서는 지도가 뜨지 않는다.
 * 그래서 배율 · 위치를 이어 가는지, 손으로 옮기면 따라가기가 멈추는지, "현재 위치" 버튼이 따라가기를 되살리는지는
 * 여기서 확인하지 못한다. 기기나 에뮬레이터에서 직접 확인해야 한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class RunRouteMapViewportTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val route = (0..10).map { i ->
        RunPoint(latitude = 37.5 + i * 0.0009, longitude = 127.0, timestamp = i * 30_000L)
    }

    @Test
    fun `a saved viewport comes back the same`() {
        val original = RunMapViewport(zoom = 14.5, latitude = 37.51, longitude = 127.02, followPaused = true)

        val saved = with(RunMapViewport.Saver) { SaverScope { true }.save(original) }
        val restored = RunMapViewport.Saver.restore(checkNotNull(saved))

        assertThat(restored).isNotNull()
        assertThat(restored!!.zoom).isEqualTo(14.5)
        assertThat(restored.latitude).isEqualTo(37.51)
        assertThat(restored.longitude).isEqualTo(127.02)
        assertThat(restored.followPaused).isTrue()
    }

    @Test
    fun `a viewport nobody has touched has no zoom or spot yet`() {
        val fresh = RunMapViewport()

        assertThat(fresh.hasZoom).isFalse()
        assertThat(fresh.hasCenter).isFalse()
        assertThat(fresh.followPaused).isFalse()
    }

    @Test
    fun `without a Naver Maps client id the map area says why instead of staying blank`() {
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                RunRouteMap(route = route, followLatest = true, modifier = Modifier.size(320.dp, 400.dp))
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("지도 키가 설정되지 않았습니다").assertIsDisplayed()
    }
}
