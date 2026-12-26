package com.windowhyun.health.ui.guide

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.windowhyun.health.core.designsystem.theme.healthColors

/**
 * 근육 그림(앞 또는 뒷모습). 주동근은 진한 주황, 보조근은 옅은 주황, 쓰지 않는 근육은 회색으로 칠한다.
 *
 * 색만으로 구분하지 않도록 주동근 · 보조근 이름은 화면의 글자(태그)로도 함께 보여 준다.
 * 그림 자체는 장식이라 화면 읽기 도구에는 숨긴다.
 *
 * @param pulse 주동근이 숨 쉬듯 밝아졌다 어두워지게 한다(끄면 정지).
 */
@Composable
fun MuscleFigure(
    face: BodyFace,
    primary: Set<MuscleGroup>,
    secondary: Set<MuscleGroup>,
    modifier: Modifier = Modifier,
    pulse: Boolean = false,
) {
    val accent = MaterialTheme.healthColors.accent
    // 쓰지 않는 근육은 글자색을 옅게 깐 회색. 라이트(흰 카드)에서도 몸 윤곽이 흐려지지 않는다.
    val rest = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val skin = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    val edge = MaterialTheme.colorScheme.background
    val beat by rememberInfiniteTransition(label = "muscle-pulse").animateFloat(
        initialValue = 0.78f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse),
        label = "beat",
    )
    val level = if (pulse) beat else 1f
    val shapes = MuscleArt.shapes(face)

    Canvas(
        modifier = modifier
            .aspectRatio(MuscleArt.WIDTH / MuscleArt.HEIGHT)
            .clearAndSetSemantics { },
    ) {
        val k = size.width / MuscleArt.WIDTH
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            for (shape in shapes) {
                val fill: Color = when {
                    shape.group in primary -> accent.copy(alpha = level)
                    shape.group in secondary -> accent.copy(alpha = 0.42f)
                    shape.group.trainable -> rest
                    else -> skin
                }
                for (poly in shape.polygons) {
                    val path = Path().apply {
                        moveTo(poly[0], poly[1])
                        var i = 2
                        while (i < poly.size - 1) {
                            lineTo(poly[i], poly[i + 1])
                            i += 2
                        }
                        close()
                    }
                    drawPath(path, fill)
                    drawPath(path, edge, style = Stroke(width = 0.35f))
                }
            }
        }
    }
}
