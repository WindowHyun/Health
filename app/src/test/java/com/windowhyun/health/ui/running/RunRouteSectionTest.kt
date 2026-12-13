package com.windowhyun.health.ui.running

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.DistanceUnit
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.ui.screenshot.ScreenshotFixture
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 러닝 결과 · 상세의 지도: 목록 안에서는 미리보기, 탭하면 크게, 경로가 없으면 이유를 적는다. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class RunRouteSectionTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var fixture: ScreenshotFixture
    private lateinit var context: Context
    private lateinit var run: Run

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fixture = ScreenshotFixture(context)
        fixture.seed()
        run = runBlocking { fixture.runs.getRun(1)!! }
    }

    @After
    fun tearDown() = fixture.close()

    private fun show(run: Run) {
        compose.setContent {
            HealthTheme(themeMode = ThemeMode.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    RunRouteSection(run = run, distanceUnit = DistanceUnit.KM)
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the map in a list is a preview that opens large on tap and closes again`() {
        show(run)
        compose.onNodeWithText("크게 보기").assertIsDisplayed()
        compose.onNodeWithText("© OpenStreetMap © CARTO").assertIsDisplayed()
        compose.onNodeWithContentDescription("지도 닫기").assertDoesNotExist()

        compose.onNode(hasContentDescription("이동 경로 지도", substring = true)).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("지도 닫기").assertIsDisplayed()

        compose.onNodeWithContentDescription("지도 닫기").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("지도 닫기").assertDoesNotExist()
    }

    @Test
    fun `the preview describes the route for screen readers`() {
        show(run)
        compose.onNode(hasContentDescription("이동 경로 지도, 총 8.20km")).assertIsDisplayed()
    }

    @Test
    fun `a run without a route says why instead of showing an empty map`() {
        show(run.copy(route = emptyList()))
        compose.onNodeWithText("기록된 경로가 없습니다").assertIsDisplayed()
        compose.onNodeWithText("크게 보기").assertDoesNotExist()
    }
}
