package com.windowhyun.health.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.windowhyun.health.ui.components.runTitle
import com.windowhyun.health.ui.components.StatusStrip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.core.model.DistanceUnit
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.core.util.formatDurationKorean
import com.windowhyun.health.core.util.formatPace
import com.windowhyun.health.core.util.formatVolume
import com.windowhyun.health.core.util.startOfWeek
import com.windowhyun.health.domain.model.Routine
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.RunStatus
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.ui.components.AccentButton
import com.windowhyun.health.ui.components.EmptyMessage
import com.windowhyun.health.ui.components.Hairline
import com.windowhyun.health.ui.components.MetricValue
import com.windowhyun.health.ui.components.OutlineBlockButton
import com.windowhyun.health.ui.components.PanelButton
import com.windowhyun.health.ui.components.SectionLabel
import com.windowhyun.health.ui.components.WordText
import kotlinx.coroutines.flow.collectLatest
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * 홈. 목표는 "앱을 켜고 두 번 안에 운동을 시작하는 것"이다.
 * 그래서 시작할 수 있는 것(오늘의 루틴 · 헬스 · 러닝)을 화면 위쪽에 크게 둔다.
 */
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onStartWorkout: (Long) -> Unit,
    onOpenGym: () -> Unit,
    onOpenRunning: () -> Unit,
    onOpenRunResult: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenRun: (Long) -> Unit,
    /** 기록이 하나도 없을 때의 "루틴 만들기". 따로 연결하지 않으면 헬스 탭으로 보낸다. */
    onCreateRoutine: () -> Unit = onOpenGym,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.startedWorkoutId.collectLatest { onStartWorkout(it) }
    }

    val recent = remember(state.recentWorkouts, state.recentRuns, state.settings) {
        recentRecords(state.recentWorkouts, state.recentRuns, state.settings.weightUnit, state.settings.distanceUnit)
    }

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        ) {
            item { Header(state.today, onOpenSettings) }

            item {
                Spacer(Modifier.height(28.dp))
                WeekSummary(state)
            }

            // 값을 먼저 꺼내 둔다. 카드 안에서 state 를 다시 읽으면, 운동이 끝나 값이 비는 순간
            // 목록이 카드를 빼기 전에 카드가 먼저 다시 그려져 빈 값을 만날 수 있다.
            val activeWorkout = state.activeWorkout
            if (activeWorkout != null) {
                item {
                    Spacer(Modifier.height(32.dp))
                    StatusStrip(
                        // 어제 시작한 채 끝내지 않은 운동이면 알려 준다(끝내기를 잊은 경우가 많다).
                        label = if (activeWorkout.date != state.today) "끝내지 않은 지난 운동" else "진행 중인 운동",
                        title = activeWorkout.displayName,
                        action = "이어하기",
                        onClick = { viewModel.startWorkout(null) },
                    )
                }
            }

            if (state.activeRun.isActive) {
                item {
                    Spacer(Modifier.height(if (activeWorkout != null) 12.dp else 32.dp))
                    StatusStrip(
                        label = if (state.activeRun.status == RunStatus.PAUSED) "러닝 일시정지" else "러닝 기록 중",
                        title = distanceParts(state.activeRun.distanceMeters, state.settings.distanceUnit).let { (n, u) ->
                            "$n$u · ${formatDurationKorean(state.activeRun.durationSeconds)}"
                        },
                        action = "돌아가기",
                        onClick = onOpenRunning,
                    )
                }
            }

            // 알림의 종료 버튼으로 끝낸 러닝은 결과 화면을 거치지 않았다. 여기서 이어서 볼 수 있다.
            if (state.activeRun.status == RunStatus.FINISHED) {
                item {
                    Spacer(Modifier.height(if (activeWorkout != null) 12.dp else 32.dp))
                    StatusStrip(
                        label = "방금 끝낸 러닝",
                        title = distanceParts(state.activeRun.distanceMeters, state.settings.distanceUnit).let { (n, u) ->
                            "$n$u · ${formatDurationKorean(state.activeRun.durationSeconds)}"
                        },
                        action = "결과 보기",
                        onClick = onOpenRunResult,
                    )
                }
            }

            // 운동이 진행 중이면 오늘의 루틴 카드는 숨긴다. 시작 버튼이 막혀 있어 눌러도 되는 것처럼 보이는
            // 죽은 버튼이 되고, 위의 "이어하기"와 화면에서 가장 큰 면을 다투기 때문이다.
            val routines = if (activeWorkout == null) state.todayRoutines else emptyList()
            items(routines, key = { "routine-${it.id}" }) { routine ->
                Spacer(Modifier.height(if (routine == routines.first()) 32.dp else 12.dp))
                TodayRoutine(
                    routine = routine,
                    onStart = { viewModel.startWorkout(routine.id) },
                )
            }

            item {
                Spacer(Modifier.height(if (routines.isEmpty()) 32.dp else 12.dp))
                StartTiles(
                    gymInProgress = activeWorkout != null,
                    runInProgress = state.activeRun.isActive,
                    onOpenGym = onOpenGym,
                    onOpenRunning = onOpenRunning,
                )
            }

            item {
                Spacer(Modifier.height(40.dp))
                SectionLabel("최근 기록")
                Spacer(Modifier.height(10.dp))
                Hairline()
            }

            if (recent.isEmpty()) {
                item {
                    // 안내만 있으면 "그래서 뭘 하라는 건지"가 남는다. 첫 단계(루틴 만들기)를 바로 눌러 갈 수 있게 한다.
                    EmptyMessage(
                        title = "아직 기록이 없습니다",
                        description = "루틴을 만들고 첫 운동을 시작해 보세요.",
                        actionLabel = "루틴 만들기",
                        onAction = onCreateRoutine,
                    )
                }
            } else {
                // 헬스와 러닝은 id 가 따로 매겨져 같은 숫자가 나온다(헬스 1번, 러닝 1번).
                // 한 목록에서 키가 겹치면 그리는 순간 앱이 죽으므로 종류를 붙인다.
                items(recent, key = { it.key }) { record ->
                    RecentRow(
                        record = record,
                        onClick = {
                            when (record) {
                                is RecentRecord.Gym -> onOpenWorkout(record.id)
                                is RecentRecord.Running -> onOpenRun(record.id)
                            }
                        },
                    )
                    Hairline()
                }
            }
        }
    }
}

@Composable
private fun Header(today: LocalDate, onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.padding(top = 12.dp)) {
            Text(
                text = "${today.year}년 ${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = String.format(Locale.US, "%02d.%02d", today.monthValue, today.dayOfMonth),
                style = MaterialTheme.typography.displayMedium,
                // 큰 글자는 왼쪽 여백이 있어 위의 작은 글자보다 안쪽에서 시작해 보인다. 눈으로 맞춘다.
                modifier = Modifier.offset(x = (-2).dp),
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Outlined.Settings, contentDescription = "설정")
        }
    }
}

/** 이번 주 요약: 세 값을 가는 세로선으로 나누고, 그 아래에 요일별로 운동한 날을 막대로 보여 준다. */
@Composable
private fun WeekSummary(state: HomeUiState) {
    val weekly = state.weekly
    val (distance, distanceUnit) = distanceParts(weekly.runDistanceMeters, state.settings.distanceUnit)
    val hours = weekly.totalDurationSeconds / 3600
    val minutes = (weekly.totalDurationSeconds % 3600) / 60

    Column {
        SectionLabel("이번 주")
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            WeekMetric("헬스", Modifier.weight(1f)) { MetricValue("${weekly.workoutCount}", "회") }
            VerticalHairline()
            WeekMetric("러닝", Modifier.weight(1.2f).padding(start = 14.dp)) { MetricValue(distance, distanceUnit) }
            VerticalHairline()
            WeekMetric("운동 시간", Modifier.weight(1.4f).padding(start = 14.dp)) {
                Row {
                    if (hours > 0) {
                        MetricValue("$hours", "시간")
                        Spacer(Modifier.width(6.dp))
                    }
                    MetricValue("$minutes", "분")
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        WeekStrip(today = state.today, activeDays = weekly.activeDays)
    }
}

@Composable
private fun WeekMetric(label: String, modifier: Modifier, value: @Composable () -> Unit) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        value()
    }
}

@Composable
private fun VerticalHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

/**
 * 일주일을 칸 일곱으로. 운동한 날은 라임 막대에 점, 오늘은 테두리로 표시한다.
 * 라임과 빈 칸의 회색은 밝기가 거의 같아(1.01:1) 흑백으로 보면 구분이 안 되므로 점을 함께 찍는다.
 */
@Composable
private fun WeekStrip(today: LocalDate, activeDays: Set<LocalDate>) {
    val start = today.startOfWeek()
    val days = remember(start) { List(7) { start.plusDays(it.toLong()) } }
    val doneNames = days.filter { it in activeDays }
        .joinToString(", ") { it.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN) }
    val description = if (doneNames.isEmpty()) "이번 주 운동한 날 없음" else "이번 주 운동한 날: $doneNames"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val colors = MaterialTheme.healthColors
        days.forEach { day ->
            val isToday = day == today
            val done = day in activeDays
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.KOREAN),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(if (done) colors.accent else MaterialTheme.colorScheme.outlineVariant)
                        .then(
                            if (isToday) {
                                Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface, MaterialTheme.shapes.extraSmall)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(colors.onAccent),
                        )
                    }
                }
            }
        }
    }
}

/** 오늘 예정된 루틴. 화면에서 유일하게 어두운 덩어리라 "지금 할 것"이 먼저 보인다. */
@Composable
private fun TodayRoutine(routine: Routine, onStart: () -> Unit) {
    val colors = MaterialTheme.healthColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(colors.panel)
            .padding(20.dp),
    ) {
        Text("오늘의 루틴", style = MaterialTheme.typography.labelMedium, color = colors.onPanel.copy(alpha = 0.6f))
        Spacer(Modifier.height(4.dp))
        Text(routine.name, style = MaterialTheme.typography.headlineMedium, color = colors.onPanel)
        Text(
            text = "운동 ${routine.exerciseCount}개 · ${routine.totalSets}세트",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onPanel.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(20.dp))
        AccentButton(text = "시작", onClick = onStart, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * 헬스 · 러닝을 바로 시작하는 큰 두 칸. 헬스는 라임 면, 러닝은 테두리.
 *
 * 이미 진행 중인 쪽은 "시작"이 아니라 "진행 중"이라고 말하고 라임 면을 내려놓는다. 위의 "이어하기" 띠가
 * 라임으로 가장 먼저 눈에 들어와야 하는데, 같은 라임 면이 한 번 더 있으면 어느 쪽이 지금 할 일인지 흐려진다.
 */
@Composable
private fun StartTiles(
    gymInProgress: Boolean,
    runInProgress: Boolean,
    onOpenGym: () -> Unit,
    onOpenRunning: () -> Unit,
) {
    val colors = MaterialTheme.healthColors
    val ink = MaterialTheme.colorScheme.onSurface
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StartTile(
            title = "헬스",
            caption = if (gymInProgress) "진행 중" else "운동 시작",
            container = if (gymInProgress) Color.Transparent else colors.accent,
            content = if (gymInProgress) ink else colors.onAccent,
            borderColor = if (gymInProgress) ink else null,
            onClick = onOpenGym,
            modifier = Modifier.weight(1f),
        )
        StartTile(
            title = "러닝",
            caption = if (runInProgress) "진행 중" else "기록 시작",
            container = Color.Transparent,
            content = ink,
            borderColor = ink,
            onClick = onOpenRunning,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StartTile(
    title: String,
    caption: String,
    container: Color,
    content: Color,
    borderColor: Color?,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val shape = MaterialTheme.shapes.small
    Column(
        modifier = modifier
            .height(116.dp)
            .clip(shape)
            .background(container)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = content)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(caption, style = MaterialTheme.typography.labelLarge, color = content)
            Text("→", style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), color = content)
        }
    }
}

/** 최근 기록 한 줄. 헬스와 러닝을 한 목록에 섞어 시간 순으로 보여 준다. */
private sealed interface RecentRecord {
    val key: String
    val startTime: Long
    val kind: String
    val date: LocalDate
    val title: String
    val detail: String
    val number: String
    val unit: String

    data class Gym(
        val id: Long,
        override val startTime: Long,
        override val date: LocalDate,
        override val title: String,
        override val detail: String,
        override val number: String,
        override val unit: String,
    ) : RecentRecord {
        override val key get() = "workout-$id"
        override val kind get() = "헬스"
    }

    data class Running(
        val id: Long,
        override val startTime: Long,
        override val date: LocalDate,
        override val title: String,
        override val detail: String,
        override val number: String,
        override val unit: String,
    ) : RecentRecord {
        override val key get() = "run-$id"
        override val kind get() = "러닝"
    }
}

private const val RECENT_ROWS = 5

private fun recentRecords(
    workouts: List<Workout>,
    runs: List<Run>,
    weightUnit: WeightUnit,
    distanceUnit: DistanceUnit,
): List<RecentRecord> {
    val gym = workouts.map { workout ->
        val volume = formatVolume(workout.totalVolume, weightUnit)
        RecentRecord.Gym(
            id = workout.id,
            startTime = workout.startTime,
            date = workout.date,
            title = workout.displayName,
            detail = "${formatDurationKorean(workout.durationSeconds)} · ${workout.totalCompletedSets}세트",
            number = volume.removeSuffix(weightUnit.label),
            unit = weightUnit.label,
        )
    }
    val running = runs.map { run ->
        val (number, unit) = distanceParts(run.distanceMeters, distanceUnit)
        RecentRecord.Running(
            id = run.id,
            startTime = run.startTime,
            date = run.date,
            title = runTitle(run),
            detail = "${formatDurationKorean(run.durationSeconds)} · 평균 ${formatPace(run.averagePaceSecPerKm, distanceUnit)}",
            number = number,
            unit = unit,
        )
    }
    return (gym + running).sortedByDescending { it.startTime }.take(RECENT_ROWS)
}

@Composable
private fun RecentRow(record: RecentRecord, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(record.kind, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "  ${recentDate(record.date)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(record.title, style = MaterialTheme.typography.titleMedium)
            WordText(
                text = record.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(12.dp))
        MetricValue(
            number = record.number,
            unit = record.unit,
            numberStyle = MaterialTheme.typography.displaySmall.copy(fontSize = 24.sp, lineHeight = 28.sp),
        )
    }
}

private fun recentDate(date: LocalDate): String =
    String.format(Locale.US, "%02d.%02d", date.monthValue, date.dayOfMonth) + " " +
        date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.KOREAN)

/** 거리를 숫자와 단위로 나눈다. 큰 숫자에 작은 단위를 붙여 보여 주기 위해서다. */
private fun distanceParts(meters: Double, unit: DistanceUnit): Pair<String, String> =
    String.format(Locale.US, "%.1f", unit.fromMeters(meters)) to unit.label
