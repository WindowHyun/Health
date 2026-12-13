package com.windowhyun.health.ui.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.windowhyun.health.core.designsystem.theme.LargeMetricTextStyle
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.core.util.formatDuration
import com.windowhyun.health.ui.components.FitText
import com.windowhyun.health.ui.components.HealthButton

/**
 * 휴식 타이머 바. 세트를 완료하면 화면 하단에 자동으로 나타난다.
 * 어두운 패널에 라임 숫자라 운동 중 곁눈질로도 남은 시간이 읽힌다.
 * 버튼은 크게, 개수는 최소로(-10 / +10 / 일시정지 / 건너뛰기).
 *
 * 끝나면 "휴식 끝"으로 바뀐다(0:00 만 남으면 멈춘 건지 끝난 건지 알 수 없다).
 * 버튼 이름은 큰 글자 설정에서도 줄이 바뀌지 않게 칸에 맞춰 줄여 그린다.
 */
@Composable
fun RestTimerBar(
    state: RestTimerState,
    onAdjust: (Int) -> Unit,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.healthColors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.panel)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = restLabel(state),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onPanel.copy(alpha = 0.7f),
            )
            Text(
                text = formatDuration(state.remainingSeconds.toLong()),
                style = LargeMetricTextStyle,
                color = colors.accent,
            )
        }

        // 남은 비율을 굵은 선으로. 기본 진행 표시줄은 얇고 둥글어 이 화면에 어울리지 않는다.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(colors.onPanel.copy(alpha = 0.18f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(state.progress.coerceIn(0f, 1f))
                    .height(4.dp)
                    .background(colors.accent),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val outline = BorderStroke(1.dp, colors.onPanel.copy(alpha = 0.45f))
            HealthButton(
                onClick = { onAdjust(-10) },
                modifier = Modifier.weight(1f),
                container = Color.Transparent,
                content = colors.onPanel,
                border = outline,
                compact = true,
            ) { ButtonLabel("-10초") }
            HealthButton(
                onClick = { onAdjust(10) },
                modifier = Modifier.weight(1f),
                container = Color.Transparent,
                content = colors.onPanel,
                border = outline,
                compact = true,
            ) { ButtonLabel("+10초") }
            HealthButton(
                onClick = onTogglePause,
                modifier = Modifier.weight(1f),
                container = Color.Transparent,
                content = colors.onPanel,
                border = outline,
                compact = true,
            ) { ButtonLabel(if (state.paused) "계속" else "일시정지") }
            HealthButton(onClick = onSkip, modifier = Modifier.weight(1f), compact = true) { ButtonLabel("건너뛰기") }
        }
    }
}

/** 타이머 바 제목. 끝났으면 "휴식 끝", 멈춰 있으면 "휴식 일시정지". */
internal fun restLabel(state: RestTimerState): String = when {
    state.remainingSeconds <= 0 -> "휴식 끝"
    state.paused -> "휴식 일시정지"
    else -> "휴식"
}

/** 버튼 안의 글자. 칸이 좁으면(큰 글자 설정) 줄이 바뀌는 대신 조금 작아진다. */
@Composable
private fun ButtonLabel(text: String) {
    FitText(text = text, style = LocalTextStyle.current, minFontSize = 11.sp)
}

/**
 * 키보드가 올라와 아래쪽 [RestTimerBar] 를 가릴 때 화면 위쪽에 대신 보이는 작은 타이머.
 * 누르면 키보드를 닫아 바를 다시 보여 준다(+10초 · 건너뛰기 같은 조작이 거기 있다).
 */
@Composable
fun RestTimerChip(
    state: RestTimerState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = formatDuration(state.remainingSeconds.toLong())
    val text = when {
        state.remainingSeconds <= 0 -> "휴식 끝"
        state.paused -> "멈춤 $time"
        else -> "휴식 $time"
    }
    HealthButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "$text. 누르면 키보드를 닫고 휴식 타이머를 보여 줍니다" },
        compact = true,
    ) { Text(text) }
}
