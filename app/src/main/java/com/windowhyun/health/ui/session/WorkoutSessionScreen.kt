package com.windowhyun.health.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.core.util.formatDuration
import com.windowhyun.health.core.util.formatVolume
import com.windowhyun.health.core.util.formatWeight
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.model.WorkoutExerciseRecord
import com.windowhyun.health.domain.model.WorkoutSet
import com.windowhyun.health.domain.usecase.SupersetGroups
import com.windowhyun.health.ui.components.AskNotificationPermissionOnce
import com.windowhyun.health.ui.components.ConfirmDialog
import com.windowhyun.health.ui.components.Hairline
import com.windowhyun.health.ui.components.HealthOutlinedButton
import com.windowhyun.health.ui.components.MetricValue
import com.windowhyun.health.ui.components.imeAboveNavigationBar
import com.windowhyun.health.ui.gym.ExercisePickerSheet
import kotlinx.coroutines.flow.collectLatest

/**
 * 헬스 운동 진행 화면.
 *
 * 화면 조작을 줄이기 위해:
 * - 지난 기록을 기본값으로 이미 채워 둔다
 * - 세트 완료는 큰 버튼 한 번
 * - 완료하면 휴식 타이머가 알아서 뜬다
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSessionScreen(
    onFinished: (Long) -> Unit,
    onDiscarded: () -> Unit,
    viewModel: WorkoutSessionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val restTimer by viewModel.restTimer.collectAsStateWithLifecycle()
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()

    var showFinishDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    // 완료한 세트가 있는 운동을 빼려 할 때만 묻는다(빈 운동은 바로 뺀다).
    var exerciseToRemove by remember { mutableStateOf<WorkoutExerciseRecord?>(null) }

    // 휴식 타이머 알림을 받으려면 알림 권한이 필요하다. 처음 한 번만 묻는다.
    AskNotificationPermissionOnce()

    // 세트 사이에 쉬는 동안 화면이 꺼지지 않게 한다. 설정에서 끌 수 있다.
    val view = LocalView.current
    val keepScreenOn = state.settings.keepScreenOnDuringWorkout
    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is WorkoutSessionEvent.Finished -> onFinished(event.workoutId)
                WorkoutSessionEvent.Discarded -> onDiscarded()
            }
        }
    }

    // 뒤로가기로 실수로 나가지 않도록 확인을 받는다.
    BackHandler { showFinishDialog = true }

    val workout = state.workout

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = workout?.displayName ?: "운동",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // 경과 시간이 이 화면의 제목이다. 숫자 폭을 맞춰 초가 바뀌어도 흔들리지 않는다.
                        Text(
                            text = formatDuration(state.elapsedSeconds),
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp, lineHeight = 32.sp),
                        )
                    }
                },
                actions = {
                    HealthOutlinedButton(
                        onClick = { showFinishDialog = true },
                        compact = true,
                        modifier = Modifier.padding(end = 12.dp),
                    ) { Text("운동 종료") }
                },
            )
        },
        bottomBar = {
            if (restTimer.visible) {
                RestTimerBar(
                    state = restTimer,
                    onAdjust = viewModel::adjustRestTimer,
                    onTogglePause = viewModel::toggleRestPause,
                    onSkip = viewModel::stopRestTimer,
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imeAboveNavigationBar(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        ) {
            item {
                SessionSummaryRow(
                    completedSets = workout?.totalCompletedSets ?: 0,
                    totalVolume = workout?.totalVolume ?: 0.0,
                    weightUnit = state.settings.weightUnit,
                )
            }

            val records = workout?.exercises.orEmpty()
            val groups = records.map { it.supersetGroup }
            itemsIndexed(records, key = { _, record -> record.id }) { index, record ->
                ExerciseBlock(
                    record = record,
                    supersetLabel = SupersetGroups.label(groups, index),
                    restsAfter = SupersetGroups.restAfter(groups, index),
                    canLinkWithPrevious = index > 0 && !SupersetGroups.isLinkedWithPrevious(groups, index),
                    onLinkSuperset = { viewModel.linkSuperset(record.id) },
                    onUnlinkSuperset = { viewModel.unlinkSuperset(record.id) },
                    lastSets = state.lastPerformance[record.exercise.id].orEmpty(),
                    weightUnit = state.settings.weightUnit,
                    defaultRestSeconds = state.settings.defaultRestSeconds,
                    onValuesChange = viewModel::updateSetValues,
                    onToggleCompleted = { set, weightKg, reps, duration ->
                        viewModel.toggleSetCompleted(set, weightKg, reps, duration, record.restSeconds)
                    },
                    onCycleSetType = viewModel::cycleSetType,
                    onAddSet = { viewModel.addSet(record.id) },
                    onRemoveSet = viewModel::removeSet,
                    onRemoveExercise = {
                        if (record.completedSets.isEmpty()) {
                            viewModel.removeExercise(record.id)
                        } else {
                            exerciseToRemove = record
                        }
                    },
                    onStartRest = { seconds -> viewModel.startRestTimer(seconds) },
                )
                Hairline()
            }

            item {
                HealthOutlinedButton(
                    onClick = { showPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("운동 추가")
                }
            }

            item {
                TextButton(
                    onClick = { showDiscardDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("이 운동 기록 버리기", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showPicker) {
        ExercisePickerSheet(
            exercises = exercises,
            // 고른 뒤에도 시트를 닫지 않는다. 여러 종목을 연달아 담을 수 있다(완료 버튼으로 닫는다).
            onPick = { viewModel.addExercise(it.id) },
            onCreate = { name, category, bodyPart, trackingType ->
                viewModel.createAndAddExercise(name, category, bodyPart, trackingType)
                showPicker = false
            },
            onDismiss = { showPicker = false },
            manager = viewModel.exerciseManager,
            addedCounts = workout?.exercises.orEmpty().groupingBy { it.exercise.id }.eachCount(),
        )
    }

    if (showFinishDialog) {
        ConfirmDialog(
            title = "운동을 종료할까요?",
            message = finishDialogMessage(workout),
            confirmLabel = "종료",
            onConfirm = {
                showFinishDialog = false
                viewModel.finishWorkout()
            },
            onDismiss = { showFinishDialog = false },
        )
    }

    exerciseToRemove?.let { record ->
        ConfirmDialog(
            title = "운동을 뺄까요?",
            message = "'${record.exercise.name}'에 완료한 세트 ${record.completedSets.size}개가 있습니다. " +
                "빼면 이 기록도 함께 사라지고 되돌릴 수 없습니다.",
            confirmLabel = "빼기",
            onConfirm = {
                exerciseToRemove = null
                viewModel.removeExercise(record.id)
            },
            onDismiss = { exerciseToRemove = null },
        )
    }

    if (showDiscardDialog) {
        ConfirmDialog(
            title = "기록을 버릴까요?",
            message = "이번 운동의 기록이 모두 삭제됩니다. 되돌릴 수 없습니다.",
            confirmLabel = "버리기",
            onConfirm = {
                showDiscardDialog = false
                viewModel.discardWorkout()
            },
            onDismiss = { showDiscardDialog = false },
        )
    }
}

/**
 * 종료 확인창 문구. 완료하지 않은 세트는 저장되지 않으므로, 몇 개가 사라지는지 알려 준다.
 * (완료 버튼을 못 누르고 끝내는 실수를 이 자리에서 잡는다.)
 */
internal fun finishDialogMessage(workout: Workout?): String {
    if (workout == null) return "운동을 종료할까요?"
    if (!workout.hasCompletedSets) return "완료한 세트가 없어 이번 운동은 기록에 남지 않습니다."
    val unfinished = workout.exercises.sumOf { record -> record.sets.count { !it.completed } }
    return if (unfinished > 0) {
        "완료하지 않은 세트 ${unfinished}개는 저장되지 않습니다. 저장하려면 세트의 체크 버튼을 먼저 눌러 주세요."
    } else {
        "모든 세트를 완료했습니다. 지금까지의 기록이 저장됩니다."
    }
}

@Composable
private fun SessionSummaryRow(completedSets: Int, totalVolume: Double, weightUnit: WeightUnit) {
    val volume = formatVolume(totalVolume, weightUnit)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Column {
            Text(
                text = "완료 세트",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MetricValue(number = "$completedSets", unit = "세트")
        }
        Column {
            Text(
                text = "총 볼륨",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MetricValue(number = volume.removeSuffix(weightUnit.label), unit = weightUnit.label)
        }
    }
    Hairline()
}

/**
 * 종목 하나. 카드로 감싸지 않고 위아래 가는 선으로만 나눈다.
 * 세트 행이 화면의 주인공이라 머리 부분은 이름과 한 줄 정보만 둔다.
 */
@Composable
private fun ExerciseBlock(
    record: WorkoutExerciseRecord,
    supersetLabel: String?,
    restsAfter: Boolean,
    canLinkWithPrevious: Boolean,
    onLinkSuperset: () -> Unit,
    onUnlinkSuperset: () -> Unit,
    lastSets: List<WorkoutSet>,
    weightUnit: WeightUnit,
    defaultRestSeconds: Int,
    onValuesChange: (WorkoutSet, Double, Int, Int) -> Unit,
    onToggleCompleted: (WorkoutSet, Double, Int, Int) -> Unit,
    onCycleSetType: (WorkoutSet) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Long) -> Unit,
    onRemoveExercise: () -> Unit,
    onStartRest: (Int) -> Unit,
) {
    Column(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (supersetLabel != null) {
                    Text(
                        text = "슈퍼셋 $supersetLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = record.exercise.name,
                    style = MaterialTheme.typography.headlineSmall,
                )
                val restText = if (restsAfter) {
                    "휴식 ${record.restSeconds ?: defaultRestSeconds}초"
                } else {
                    "쉬지 않고 다음 운동으로"
                }
                Text(
                    text = "${record.exercise.bodyPart.label} · $restText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { onStartRest(record.restSeconds ?: defaultRestSeconds) }) {
                Text("휴식 시작")
            }
            IconButton(onClick = onRemoveExercise) {
                Icon(Icons.Filled.Delete, contentDescription = "운동 빼기", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (canLinkWithPrevious) {
            TextButton(onClick = onLinkSuperset) { Text("앞 운동과 슈퍼셋으로 묶기") }
        } else if (supersetLabel != null) {
            TextButton(onClick = onUnlinkSuperset) { Text("슈퍼셋에서 빼기") }
        }

        LastPerformanceBlock(
            lastSets = lastSets,
            trackingType = record.exercise.trackingType,
            weightUnit = weightUnit,
        )

        Spacer(Modifier.height(12.dp))

        // 칸 안에는 숫자만 있다. 단위(kg · 회)는 첫 줄 위에 한 번만 적는다.
        if (record.sets.isNotEmpty()) {
            SetColumnHeader(
                trackingType = record.exercise.trackingType,
                weightUnit = weightUnit,
            )
        }

        record.sets.forEach { set ->
            SetRow(
                set = set,
                weightUnit = weightUnit,
                trackingType = record.exercise.trackingType,
                onValuesChange = { weightKg, reps, duration ->
                    onValuesChange(set, weightKg, reps, duration)
                },
                onToggleCompleted = { weightKg, reps, duration ->
                    onToggleCompleted(set, weightKg, reps, duration)
                },
                onCycleSetType = { onCycleSetType(set) },
                onRemove = { onRemoveSet(set.id) },
                modifier = Modifier.padding(vertical = 3.dp),
            )
        }

        HealthOutlinedButton(
            onClick = onAddSet,
            compact = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("세트 추가")
        }
    }
}

@Composable
private fun LastPerformanceBlock(
    lastSets: List<WorkoutSet>,
    trackingType: ExerciseTrackingType,
    weightUnit: WeightUnit,
) {
    Text(
        text = lastPerformanceText(lastSets, trackingType, weightUnit),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/**
 * "지난 운동" 한 줄. 종목의 기록 방식대로 적는다.
 *
 * 시간이나 횟수만 재는 종목은 중량·횟수가 0 으로 저장된다. 전부 "중량×횟수"로 쓰면
 * 플랭크가 "0kg×0", 풀업이 "0kg×12" 로 나온다.
 */
internal fun lastPerformanceText(
    lastSets: List<WorkoutSet>,
    trackingType: ExerciseTrackingType,
    weightUnit: WeightUnit,
): String {
    if (lastSets.isEmpty()) return "지난 기록 없음 — 첫 기록을 만들어 보세요."
    return "지난 운동  " + lastSets.joinToString(" · ") { set ->
        when (trackingType) {
            ExerciseTrackingType.WEIGHT_REPS -> "${formatWeight(set.weightKg, weightUnit)}×${set.reps}"
            ExerciseTrackingType.REPS_ONLY -> "${set.reps}회"
            ExerciseTrackingType.TIME -> formatDuration(set.durationSeconds.toLong())
        }
    }
}
