package com.windowhyun.health.ui.running

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.core.designsystem.theme.HugeMetricTextStyle
import com.windowhyun.health.core.designsystem.theme.LargeMetricTextStyle
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.core.util.formatDistance
import com.windowhyun.health.core.util.formatDistanceValue
import com.windowhyun.health.core.util.formatDuration
import com.windowhyun.health.core.util.formatPace
import com.windowhyun.health.domain.model.RunStatus
import com.windowhyun.health.ui.components.healthSegmentedColors
import com.windowhyun.health.ui.components.FitMetricValue
import com.windowhyun.health.ui.components.FitText
import com.windowhyun.health.ui.components.Hairline
import com.windowhyun.health.ui.components.HealthButton
import java.util.Locale

/**
 * 러닝 진행 화면.
 *
 * 달리면서 보는 화면이므로 거리와 페이스를 가장 크게 두고,
 * 버튼은 화면 아래쪽에 큰 것 하나(일시정지)만 둔다.
 */
@Composable
fun RunActiveScreen(
    onFinished: () -> Unit,
    viewModel: RunActiveViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tracking = state.tracking
    val context = LocalContext.current

    // 기본은 큰 숫자 화면. 지도는 필요할 때만 한 번 눌러서 본다.
    var showMap by remember { mutableStateOf(false) }
    // 지도는 숫자 화면으로 가면 사라진다. 돌아왔을 때 보던 배율과 자리를 이어 가도록 여기서 들고 있는다.
    val mapViewport = rememberRunMapViewport()

    // 달리는 동안에는 화면이 꺼지지 않도록 한다.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // 실수로 화면을 벗어나지 않도록 뒤로가기는 막는다(종료는 아래 버튼으로).
    // 아무 반응이 없으면 앱이 먹통인 줄 알기 때문에, 막았다는 것과 어떻게 끝내는지를 짧게 알린다.
    var lastToast by remember { mutableStateOf<Toast?>(null) }
    BackHandler(enabled = tracking.isActive) {
        lastToast?.cancel()
        val message = if (tracking.status == RunStatus.PAUSED) {
            "아래 종료 버튼으로 마칠 수 있습니다"
        } else {
            "일시정지한 뒤 종료할 수 있습니다"
        }
        lastToast = Toast.makeText(context, message, Toast.LENGTH_SHORT).also { it.show() }
    }

    LaunchedEffect(tracking.status) {
        if (tracking.status == RunStatus.FINISHED) onFinished()
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GpsIndicator(accuracyMeters = tracking.lastAccuracyMeters, signalLost = tracking.signalLost)
                }
                // 누르면 바뀔 화면의 이름을 적은 버튼 하나는 지금 어디에 있는지 알 수 없다
                // (지도 화면에서 "기록" 이 떠 있으면 기록을 시작하라는 말로도 읽힌다). 둘 다 보이게 두고 지금 것을 칠한다.
                ViewToggle(showMap = showMap, onChange = { showMap = it })
            }

            if (tracking.status == RunStatus.PAUSED) {
                PauseBanner(
                    autoPaused = tracking.autoPaused,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            tracking.goal.progress(tracking.distanceMeters, tracking.durationSeconds)?.let { progress ->
                GoalProgress(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (showMap) {
                    MapPane(state = state, viewport = mapViewport, modifier = Modifier.weight(1f))
                } else {
                    MetricsPane(
                        state = state,
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }

            when (tracking.status) {
                RunStatus.TRACKING -> HealthButton(
                    onClick = viewModel::pause,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(88.dp),
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(32.dp))
                    Text(text = "일시정지", style = MaterialTheme.typography.headlineSmall)
                }

                RunStatus.PAUSED -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HealthButton(
                        onClick = viewModel::resume,
                        modifier = Modifier
                            .weight(1f)
                            .height(88.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(32.dp))
                        Text("계속", style = MaterialTheme.typography.titleLarge)
                    }
                    HealthButton(
                        onClick = viewModel::finish,
                        container = MaterialTheme.colorScheme.error,
                        content = MaterialTheme.colorScheme.onError,
                        modifier = Modifier
                            .weight(1f)
                            .height(88.dp),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(32.dp))
                        Text("종료", style = MaterialTheme.typography.titleLarge)
                    }
                }

                else -> Unit
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/** 숫자 화면 | 지도 화면. 기록 화면(HistoryScreen)의 구분 막대와 같은 모양이다. */
@Composable
private fun ViewToggle(showMap: Boolean, onChange: (Boolean) -> Unit) {
    val options = listOf(false to "숫자", true to "지도")
    SingleChoiceSegmentedButtonRow(modifier = Modifier.heightIn(min = 44.dp)) {
        options.forEachIndexed { index, (isMap, label) ->
            SegmentedButton(
                selected = showMap == isMap,
                onClick = { onChange(isMap) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = options.size,
                    baseShape = MaterialTheme.shapes.medium,
                ),
                icon = {},
                colors = healthSegmentedColors(),
            ) { Text(label) }
        }
    }
}

/**
 * 멈춰 있다는 것을 숫자 화면에서도 한눈에 알 수 있게 하는 띠.
 * 숫자가 그대로 보여서 멈춘 줄 모르고 서 있는 일이 없도록 한다.
 * 저절로 멈춘 것은 주황, 직접 멈춘 것은 검정(다크에서는 흰색)으로 구분한다.
 */
@Composable
private fun PauseBanner(autoPaused: Boolean, modifier: Modifier = Modifier) {
    val container = if (autoPaused) MaterialTheme.healthColors.accent else MaterialTheme.colorScheme.inverseSurface
    val content = if (autoPaused) MaterialTheme.healthColors.onAccent else MaterialTheme.colorScheme.inverseOnSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(container)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            // 나타나는 순간 화면 읽기 도구가 읽어 준다.
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Pause,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (autoPaused) "자동 일시정지 · 움직이면 이어집니다" else "일시정지 중",
            style = MaterialTheme.typography.titleSmall,
            color = content,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** 목표 대비 진행. 가는 구분선 위에 주황 선을 굵게 얹는다. */
@Composable
private fun GoalProgress(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(6.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(6.dp)
                .background(MaterialTheme.healthColors.accent),
        )
    }
}

/**
 * 큰 숫자 화면. 달리면서 흘깃 보는 용도라 거리를 가장 크게, 그다음 현재 페이스를 크게 둔다.
 * 값 사이는 가는 선으로만 나눈다.
 */
@Composable
private fun MetricsPane(state: RunActiveUiState, modifier: Modifier = Modifier) {
    val tracking = state.tracking
    val unit = state.settings.distanceUnit
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        BigMetric(
            label = "거리",
            number = formatDistanceValue(tracking.distanceMeters, unit),
            unit = unit.label,
            size = 96.sp,
        )
        Hairline(Modifier.padding(vertical = 12.dp))
        BigMetric(
            label = "현재 페이스",
            number = formatPace(tracking.currentPaceSecPerKm, unit),
            unit = "/${unit.label}",
            size = 64.sp,
        )
        Hairline(Modifier.padding(vertical = 12.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            MetricColumn(label = "시간", value = formatDuration(tracking.durationSeconds), modifier = Modifier.weight(1f))
            MetricColumn(
                label = "평균 페이스",
                value = formatPace(tracking.averagePaceSecPerKm, unit),
                modifier = Modifier.weight(1f),
            )
        }

        if (tracking.stepCountAvailable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            ) {
                MetricColumn(
                    label = "걸음",
                    value = String.format(Locale.US, "%,d", tracking.steps),
                    modifier = Modifier.weight(1f),
                )
                MetricColumn(
                    label = "케이던스",
                    value = "${tracking.cadenceStepsPerMinute} spm",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (tracking.laps.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Lap",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Hairline(Modifier.padding(top = 8.dp))
            // 최근 Lap 이 위로 오게 뒤집어 보여 준다.
            tracking.laps.reversed().take(3).forEach { lap ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${lap.lapNumber}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = formatDistance(lap.distanceMeters, unit),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = formatPace(lap.paceSecPerKm, unit),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Hairline()
            }
        }
    }
}

/**
 * 지도 화면. 지도 아래에 핵심 숫자만 둔다.
 *
 * 거리와 현재 페이스는 두 칸에 크게 둔다. 세 칸으로 나누면 칸이 좁아 "10.52km" 나 "1:05:23" 이 잘렸다.
 * 시간은 걸음 수와 상관없이 늘 보이게 한다.
 */
@Composable
private fun MapPane(state: RunActiveUiState, viewport: RunMapViewport, modifier: Modifier = Modifier) {
    val tracking = state.tracking
    val unit = state.settings.distanceUnit
    Column(modifier = modifier.fillMaxWidth()) {
        RunRouteMap(
            route = tracking.route,
            followLatest = true,
            description = "러닝 경로 지도",
            emptyTitle = "GPS 신호를 찾는 중입니다",
            emptyHint = "탁 트인 곳에서는 더 빨리 잡힙니다.",
            viewport = viewport,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(MaterialTheme.shapes.medium),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricColumn(
                    label = "거리",
                    value = formatDistance(tracking.distanceMeters, unit),
                    valueSize = 32.sp,
                    modifier = Modifier.weight(1f),
                )
                MetricColumn(
                    label = "현재 페이스",
                    value = formatPace(tracking.currentPaceSecPerKm, unit),
                    valueSize = 32.sp,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricColumn(
                    label = "시간",
                    value = formatDuration(tracking.durationSeconds),
                    modifier = Modifier.weight(1f),
                )
                if (tracking.stepCountAvailable) {
                    MetricColumn(
                        label = "걸음",
                        value = String.format(Locale.US, "%,d", tracking.steps),
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    MetricColumn(
                        label = "평균 페이스",
                        value = formatPace(tracking.averagePaceSecPerKm, unit),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * 가장 크게 보이는 값 하나(거리 · 현재 페이스). 큰 숫자에 작은 단위를 붙인다.
 * 글자 크기 설정을 키우거나 값이 길어져도 줄이 바뀌지 않게, 폭에 맞춰 줄인다.
 */
@Composable
private fun BigMetric(label: String, number: String, unit: String, size: TextUnit) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FitMetricValue(
            number = number,
            unit = unit,
            numberStyle = HugeMetricTextStyle.copy(fontSize = size, lineHeight = size),
            minFontSize = (size.value / 2).sp,
        )
    }
}

/**
 * 라벨 + 값. 값은 칸 폭 안에 한 줄로 들어오게 줄인다. 한 줄에 같이 놓인 칸들은 대개 같은 크기로 남고,
 * 정말 안 들어가는 칸만 작아진다(예전에는 "0.09km" 가 "0.09k" / "m" 으로, 요즘은 "10.5…" 로 잘렸다).
 */
@Composable
private fun MetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueSize: TextUnit = 24.sp,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FitText(
            text = value,
            style = LargeMetricTextStyle.copy(fontSize = valueSize, lineHeight = (valueSize.value * 1.15f).sp),
            minFontSize = 16.sp,
        )
    }
}

@Composable
private fun GpsIndicator(accuracyMeters: Float?, signalLost: Boolean) {
    if (signalLost) {
        // 거리가 쌓이지 않는 것을 모르고 계속 달리지 않도록 눈에 띄게 알린다.
        Text(
            text = "위치를 받지 못하고 있습니다\n거리가 기록되지 않습니다",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
        )
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val good = accuracyMeters != null && accuracyMeters <= 20f
        Icon(
            imageVector = if (good) Icons.Filled.GpsFixed else Icons.Filled.GpsNotFixed,
            contentDescription = null,
            // outline 은 흰 바탕에서 2.8:1 이라 아이콘에 요구되는 3:1 에도 못 미친다. 상태는 모양(채움/빈 조준점)으로도 구분된다.
            tint = if (good) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = accuracyMeters?.let { "GPS ±${it.toInt()}m" } ?: "GPS 신호 찾는 중",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
