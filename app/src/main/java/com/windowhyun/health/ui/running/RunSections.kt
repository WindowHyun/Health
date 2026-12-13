package com.windowhyun.health.ui.running

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.core.model.DistanceUnit
import com.windowhyun.health.core.util.formatDistance
import com.windowhyun.health.core.util.formatDistanceValue
import com.windowhyun.health.core.util.formatDuration
import com.windowhyun.health.core.util.formatPace
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.RunLap
import com.windowhyun.health.domain.model.RunPoint
import com.windowhyun.health.ui.components.MetricValue
import com.windowhyun.health.ui.components.StatCard
import java.util.Locale

/**
 * 러닝 결과와 러닝 상세가 같은 내용을 보여 주므로, 화면이 갈라지지 않도록
 * 지표·경로·Lap 을 한곳에 모아 두고 양쪽에서 가져다 쓴다.
 */

/** 시간·페이스·칼로리, 그리고 걸음 센서가 잡혔으면 걸음·케이던스·보폭까지. */
@Composable
fun RunStatGrid(
    run: Run,
    distanceUnit: DistanceUnit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatCard(
                label = "총 시간",
                value = formatDuration(run.durationSeconds),
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "평균 페이스",
                value = formatPace(run.averagePaceSecPerKm, distanceUnit),
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatCard(
                label = "최고 페이스",
                value = formatPace(run.bestPaceSecPerKm, distanceUnit),
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "칼로리",
                value = "${run.calories}kcal",
                modifier = Modifier.weight(1f),
            )
        }
        if (run.steps > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(
                    label = "걸음",
                    value = String.format(Locale.US, "%,d", run.steps),
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "케이던스",
                    value = "${run.cadenceStepsPerMinute} spm",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "보폭",
                    value = String.format(Locale.US, "%.2f m", run.strideMeters),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // 목표를 걸고 뛴 러닝이면 얼마나 채웠는지 같이 보여 준다.
        RunGoalLine(run = run, distanceUnit = distanceUnit)
    }
}

@Composable
private fun RunGoalLine(run: Run, distanceUnit: DistanceUnit) {
    val goal = runGoalText(run, distanceUnit) ?: return
    Text(
        text = goal,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 목표 대비 달성률. 자유 러닝이면 null. */
internal fun runGoalText(run: Run, distanceUnit: DistanceUnit): String? {
    if (run.goalValue <= 0.0) return null
    return when (run.goalType) {
        com.windowhyun.health.domain.model.RunGoalType.FREE -> null
        com.windowhyun.health.domain.model.RunGoalType.DISTANCE -> {
            val percent = (run.distanceMeters / run.goalValue * 100).toInt()
            "목표 ${formatDistance(run.goalValue, distanceUnit)} 중 $percent% 달성"
        }
        com.windowhyun.health.domain.model.RunGoalType.DURATION -> {
            val percent = (run.durationSeconds / run.goalValue * 100).toInt()
            "목표 ${formatDuration(run.goalValue.toLong())} 중 $percent% 달성"
        }
    }
}

/**
 * 지도와, 타일을 못 받았을 때의 안내 문구.
 *
 * 이 지도는 미리보기다. 긴 화면 안에서 지도가 손가락을 받으면 세로로 밀어 넘기려던 손이 지도를 끌어서
 * 화면이 안 넘어가므로, 지도 위에서는 넘기기만 되고 탭하면 크게 열어서 옮기고 확대할 수 있다.
 * 경로가 없는 러닝(위치를 못 받은 러닝)은 빈 세계 지도 대신 이유를 적는다.
 */
@Composable
fun RunRouteSection(run: Run, distanceUnit: DistanceUnit, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val description = "이동 경로 지도, 총 ${formatDistance(run.distanceMeters, distanceUnit)}"

    Column(modifier = modifier) {
        if (run.route.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(20.dp),
            ) {
                Text(
                    text = "기록된 경로가 없습니다",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "이 러닝에는 위치가 기록되지 않았습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else {
            RunRouteMap(
                route = run.route,
                onExpand = { expanded = true },
                description = description,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(MaterialTheme.shapes.small),
            )
            val tileStatus by rememberMapTileStatus(hasRoute = true)
            tileStatus?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }

    if (expanded) {
        RouteMapDialog(route = run.route, description = description, onDismiss = { expanded = false })
    }
}

/** 경로를 화면 가득 보여 주는 창. 여기서는 손으로 옮기고 확대할 수 있다. 뒤로 가기로도 닫힌다. */
@Composable
private fun RouteMapDialog(route: List<RunPoint>, description: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.fillMaxSize()) {
                RunRouteMap(
                    route = route,
                    description = description,
                    modifier = Modifier.fillMaxSize(),
                    // 창이 하단 시스템 바 밑까지 내려가 SDK 가 그리는 네이버 로고가 가려진다(로고는 지우면 안 된다).
                    logoBottomMarginDp = 40,
                )
                FilledIconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "지도 닫기")
                }
            }
        }
    }
}

/**
 * 구간별 페이스. 숫자만 나열하면 어디서 처졌는지 한눈에 안 들어와서
 * 가장 빠른 구간을 꽉 찬 막대로 두고 상대 길이로 그린다.
 */
fun LazyListScope.runLapItems(
    laps: List<RunLap>,
    distanceUnit: DistanceUnit,
) {
    if (laps.isEmpty()) return
    val paces = laps.map { it.paceSecPerKm }.filter { it > 0 }
    val fastest = paces.minOrNull() ?: 0.0
    val slowest = paces.maxOrNull() ?: 0.0

    // Lap 번호는 기록이 복구되면 겹칠 수 있다. 키가 겹치면 앱이 죽으므로 순서로 구분한다.
    itemsIndexed(laps, key = { index, _ -> "lap-$index" }) { _, lap ->
        // 느린 구간도 최소 35% 는 채워서 막대가 사라지지 않게 한다.
        val ratio = when {
            lap.paceSecPerKm <= 0.0 -> 0f
            slowest <= fastest -> 1f
            else -> (0.35 + 0.65 * (slowest - lap.paceSecPerKm) / (slowest - fastest)).toFloat()
        }
        LapRow(
            lap = lap,
            distanceUnit = distanceUnit,
            ratio = ratio,
            isFastest = lap.paceSecPerKm > 0 && lap.paceSecPerKm == fastest && laps.size > 1,
        )
    }
}

@Composable
private fun LapRow(
    lap: RunLap,
    distanceUnit: DistanceUnit,
    ratio: Float,
    isFastest: Boolean,
) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${lap.lapNumber}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(24.dp),
            )
            Text(
                text = formatPace(lap.paceSecPerKm, distanceUnit),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isFastest) FontWeight.ExtraBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(72.dp),
            )
            PaceBar(ratio = ratio, highlight = isFastest, modifier = Modifier.weight(1f))
            Text(
                text = formatDuration(lap.durationSeconds),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        if (lap.distanceMeters > 0) {
            Text(
                text = formatDistance(lap.distanceMeters, distanceUnit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp),
            )
        }
    }
}

/** 가장 빠른 구간은 라임, 나머지는 회색. 막대 길이가 곧 상대 속도라 색을 못 봐도 읽힌다. */
@Composable
private fun PaceBar(ratio: Float, highlight: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(8.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(ratio.coerceIn(0f, 1f))
                .height(8.dp)
                .background(
                    if (highlight) MaterialTheme.healthColors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                ),
        )
    }
}

/** 러닝 결과 · 상세가 같이 쓰는 머리글: 날짜 줄과 아주 큰 거리. */
@Composable
fun RunHeadline(dateText: String, distanceMeters: Double, unit: DistanceUnit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = dateText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MetricValue(
            number = formatDistanceValue(distanceMeters, unit),
            unit = unit.label,
            numberStyle = MaterialTheme.typography.displayLarge,
        )
    }
}
