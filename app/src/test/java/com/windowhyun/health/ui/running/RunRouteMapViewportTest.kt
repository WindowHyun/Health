package com.windowhyun.health.ui.running

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.domain.model.RunPoint
import com.windowhyun.health.domain.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 러닝 중 지도: 숫자 화면에 갔다 돌아와도 보던 배율과 자리를 이어 가고,
 * 손으로 끌면 따라가기를 멈추지만 살짝 누르기만 해서는 멈추지 않는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class RunRouteMapViewportTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** 위도로 약 100m 씩 열 번 올라간 경로. 마지막 점이 지금 위치다. */
    private val route = (0..10).map { i ->
        RunPoint(latitude = 37.5 + i * 0.0009, longitude = 127.0, timestamp = i * 30_000L)
    }
    private val latest = route.last()

    private var mapShown by mutableStateOf(true)

    private fun show(viewport: RunMapViewport) {
        mapShown = true
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                if (mapShown) {
                    RunRouteMap(
                        route = route,
                        followLatest = true,
                        viewport = viewport,
                        modifier = Modifier.size(320.dp, 400.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** 숫자 화면으로 갔다가 지도 화면으로 돌아온다. 지도 화면은 그 사이 사라졌다가 새로 만들어진다. */
    private fun leaveAndComeBack() {
        mapShown = false
        compose.waitForIdle()
        mapShown = true
        compose.waitForIdle()
    }

    private fun mapView(): MapView {
        fun find(view: View): MapView? {
            if (view is MapView) return view
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        return checkNotNull(find(compose.activity.window.decorView)) { "화면에 지도가 없습니다" }
    }

    /** 손으로 [dx] 픽셀만큼 끈다. */
    private fun drag(view: MapView, dx: Float) {
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        val move = MotionEvent.obtain(0L, 50L, MotionEvent.ACTION_MOVE, 100f + dx, 100f, 0)
        val up = MotionEvent.obtain(0L, 100L, MotionEvent.ACTION_UP, 100f + dx, 100f, 0)
        compose.runOnUiThread {
            view.dispatchTouchEvent(down)
            view.dispatchTouchEvent(move)
            view.dispatchTouchEvent(up)
        }
        compose.waitForIdle()
    }

    private fun tap(view: MapView) {
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
        val up = MotionEvent.obtain(0L, 80L, MotionEvent.ACTION_UP, 100f, 100f, 0)
        compose.runOnUiThread {
            view.dispatchTouchEvent(down)
            view.dispatchTouchEvent(up)
        }
        compose.waitForIdle()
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
    fun `the first time the map opens at running zoom and follows the runner`() {
        val viewport = RunMapViewport()
        show(viewport)

        val view = mapView()
        assertThat(view.zoomLevelDouble).isEqualTo(17.0)
        assertThat(view.mapCenter.latitude).isWithin(0.001).of(latest.latitude)
        assertThat(viewport.followPaused).isFalse()
    }

    @Test
    fun `coming back keeps the zoom the runner chose and the spot they were looking at`() {
        val viewport = RunMapViewport()
        show(viewport)
        val before = mapView()

        // 달리다 지도를 줄이고 다른 쪽을 본 상황. 손으로 옮기면 터치 처리가 따라가기를 멈춘다.
        compose.runOnUiThread {
            before.controller.setZoom(13.0)
            before.controller.setCenter(GeoPoint(37.40, 127.20))
        }
        compose.waitForIdle()
        viewport.followPaused = true

        leaveAndComeBack()

        val after = mapView()
        assertThat(after).isNotSameInstanceAs(before)
        assertThat(after.zoomLevelDouble).isEqualTo(13.0)
        assertThat(after.mapCenter.latitude).isWithin(0.01).of(37.40)
        assertThat(after.mapCenter.longitude).isWithin(0.01).of(127.20)
        assertThat(viewport.followPaused).isTrue()
        // 따라가기가 멈춘 채라서 "현재 위치" 버튼도 그대로 떠 있다.
        compose.onNodeWithContentDescription("현재 위치로 이동").assertIsDisplayed()
    }

    @Test
    fun `coming back while following keeps the zoom but keeps following the runner`() {
        val viewport = RunMapViewport()
        show(viewport)
        val before = mapView()
        compose.runOnUiThread { before.controller.setZoom(15.0) }
        compose.waitForIdle()

        leaveAndComeBack()

        val after = mapView()
        assertThat(after.zoomLevelDouble).isEqualTo(15.0)
        assertThat(after.mapCenter.latitude).isWithin(0.001).of(latest.latitude)
        assertThat(viewport.followPaused).isFalse()
    }

    @Test
    fun `dragging the map pauses following and a plain tap does not`() {
        val viewport = RunMapViewport()
        show(viewport)

        tap(mapView())
        assertThat(viewport.followPaused).isFalse()

        drag(mapView(), dx = 120f)
        assertThat(viewport.followPaused).isTrue()
    }

    @Test
    fun `the current location button resumes following`() {
        val viewport = RunMapViewport()
        show(viewport)
        viewport.followPaused = true
        compose.waitForIdle()

        compose.onNodeWithContentDescription("현재 위치로 이동").performClick()
        compose.waitForIdle()

        assertThat(viewport.followPaused).isFalse()
    }
}
