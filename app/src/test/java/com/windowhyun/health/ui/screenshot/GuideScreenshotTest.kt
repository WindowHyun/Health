package com.windowhyun.health.ui.screenshot

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.ui.guide.BodyFace
import com.windowhyun.health.ui.guide.ExerciseIllustrations
import com.windowhyun.health.ui.guide.MuscleFigure
import com.windowhyun.health.ui.guide.PoseIllustration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 근육 그림과 자세 일러스트를 build/screenshots 에 남긴다. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h1500dp-xxhdpi")
class GuideScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            HealthTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(16.dp)) { content() }
            }
        }
        compose.saveScreenshot(name)
    }

    @Test
    fun `poses dark`() = shoot("guide_poses_dark", dark = true) {
        ExerciseIllustrations.all.forEach { e ->
            Text(e.name, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PoseIllustration(e, phase = 0f, modifier = Modifier.weight(1f))
                PoseIllustration(e, phase = 1f, modifier = Modifier.weight(1f))
            }
        }
    }

    @Test
    fun `poses light`() = shoot("guide_poses_light", dark = false) {
        ExerciseIllustrations.all.take(3).forEach { e ->
            Text(e.name, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PoseIllustration(e, phase = 0f, modifier = Modifier.weight(1f))
                PoseIllustration(e, phase = 1f, modifier = Modifier.weight(1f))
            }
        }
    }

    @Test
    fun `muscles dark`() = shoot("guide_muscles_dark", dark = true) {
        listOf(ExerciseIllustrations.squat, ExerciseIllustrations.pullUp).forEach { e ->
            Text(e.name, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MuscleFigure(BodyFace.FRONT, e.primary, e.secondary, Modifier.weight(1f))
                MuscleFigure(BodyFace.BACK, e.primary, e.secondary, Modifier.weight(1f))
            }
        }
    }
}
