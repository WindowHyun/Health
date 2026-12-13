package com.windowhyun.health.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/**
 * 주어진 폭 안에 한 줄로 들어오게 글자 크기를 줄여서 그린다. 키우지는 않는다.
 *
 * 러닝 중에 보는 큰 숫자는 값이 길어지거나(10km 넘게 뛰면 "10.52km", 한 시간이 넘으면 "1:05:23")
 * 기기의 글자 크기 설정이 커지면 칸에 안 들어가 "…" 로 잘리거나 줄이 바뀐다. 달리다 힐끗 보는
 * 숫자가 잘려 보이는 것보다 조금 작아지는 쪽이 낫다. 크기는 [minFontSize] 아래로는 줄이지 않는다.
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    minFontSize: TextUnit = 12.sp,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = modifier) {
        val maxWidth = constraints.maxWidth
        val fitted = remember(text, style, maxWidth, minFontSize, measurer) {
            if (maxWidth == Constraints.Infinity) style else measurer.fitStyle(text, style, maxWidth, minFontSize)
        }
        Text(
            text = text,
            style = fitted,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * [MetricValue] 와 같은 "큰 숫자 + 작은 단위" 인데, 숫자가 단위까지 포함한 폭 안에 들어오게 줄인다.
 */
@Composable
fun FitMetricValue(
    number: String,
    unit: String,
    numberStyle: TextStyle,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 24.sp,
) {
    val measurer = rememberTextMeasurer()
    val unitStyle = MaterialTheme.typography.labelLarge
    // MetricValue 가 숫자와 단위 사이에 두는 간격.
    val gapPx = with(LocalDensity.current) { 2.dp.roundToPx() }
    BoxWithConstraints(modifier = modifier) {
        val maxWidth = constraints.maxWidth
        val fitted = remember(number, unit, numberStyle, unitStyle, maxWidth, minFontSize, measurer, gapPx) {
            if (maxWidth == Constraints.Infinity) {
                numberStyle
            } else {
                val unitWidth = measurer.measure(unit, unitStyle, softWrap = false, maxLines = 1).size.width
                measurer.fitStyle(number, numberStyle, maxWidth - unitWidth - gapPx, minFontSize)
            }
        }
        MetricValue(number = number, unit = unit, numberStyle = fitted, maxLines = 1, softWrap = false)
    }
}

/**
 * [text] 가 [maxWidthPx] 안에 한 줄로 들어오는 글자 크기로 줄인 스타일을 돌려준다.
 * 이미 들어오면 그대로, [minFontSize] 까지 줄여도 안 들어오면 [minFontSize] 로 돌려준다.
 */
internal fun TextMeasurer.fitStyle(
    text: String,
    style: TextStyle,
    maxWidthPx: Int,
    minFontSize: TextUnit,
): TextStyle {
    if (maxWidthPx <= 0 || text.isEmpty() || !style.fontSize.isSpecified) return style

    var current = style
    // 자간이 글자 크기와 같이 줄지 않아서 한 번에 딱 맞지 않을 수 있다. 몇 번 더 줄여 본다.
    repeat(FIT_PASSES) {
        val width = measure(text, current, softWrap = false, maxLines = 1).size.width
        if (width <= maxWidthPx) return current

        val target = current.fontSize.value * (maxWidthPx.toFloat() / width) * FIT_MARGIN
        val next = target.coerceAtLeast(minFontSize.value)
        if (next >= current.fontSize.value) return current
        val ratio = next / current.fontSize.value
        current = current.copy(
            fontSize = next.sp,
            lineHeight = if (current.lineHeight.isSpecified) (current.lineHeight.value * ratio).sp else current.lineHeight,
        )
    }
    return current
}

private const val FIT_PASSES = 4

/** 반올림 오차로 한 줄 끝에서 줄이 바뀌지 않도록 조금 여유를 둔다. */
private const val FIT_MARGIN = 0.98f
