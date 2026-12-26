package com.windowhyun.health.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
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
import com.windowhyun.health.ui.components.EmptyMessage
import com.windowhyun.health.domain.model.FiveThreeOne
import com.windowhyun.health.domain.model.FiveThreeOnePlan
import com.windowhyun.health.domain.model.WeightSuggestion
import com.windowhyun.health.ui.components.Hairline
import com.windowhyun.health.ui.guide.ExerciseGuidePanel
import com.windowhyun.health.ui.components.HealthButton
import com.windowhyun.health.ui.components.HealthOutlinedButton
import com.windowhyun.health.ui.components.MetricValue
import com.windowhyun.health.ui.components.openExerciseVideo
import com.windowhyun.health.ui.components.contentAboveKeyboard
import com.windowhyun.health.ui.components.rememberImeVisible
import com.windowhyun.health.ui.gym.ExercisePickerSheet
import kotlinx.coroutines.flow.collectLatest

/**
 * 헬스 운동 진행 화면.
 *
 * 화면 조작을 줄이기 위해:
 * - 지난 기록을 기본값으로 이미 채워 둔다
 * - 세트 완료는 큰 버튼 한 번
 * - 완료하면 휴식 타이머가 알아서 뜬다
 *
 * 뒤로 가기는 운동을 끝내는 것이 아니다. "계속하기 · 나중에 이어하기 · 운동 종료" 중에 고르게 하고,
 * [onLeave] 로 나가도 기록은 그대로 남아 홈이나 헬스 탭에서 이어서 할 수 있다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSessionScreen(
    onFinished: (Long) -> Unit,
    onDiscarded: () -> Unit,
    onLeave: () -> Unit = {},
    viewModel: WorkoutSessionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val restTimer by viewModel.restTimer.collectAsStateWithLifecycle()
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()

    var showLeaveDialog by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    // 완료한 세트가 있는 종목을 빼려 할 때만 묻는다(빈 종목은 바로 뺀다).
    var exerciseToRemove by remember { mutableStateOf<WorkoutExerciseRecord?>(null) }

    // 휴식 타이머 알림을 받으려면 알림 권한이 필요하다. 타이머가 처음 시작될 때 이유를 알리고 한 번만 묻는다.
    AskNotificationPermissionOnce(trigger = restTimer.visible)

    // 키보드가 올라오면 아래쪽 타이머 바는 키보드 뒤로 숨어 버리고, 바 높이만큼 목록도 밀려 올라간다.
    // 그동안에는 바를 접고 남은 시간을 위쪽에 작게 보여 준다.
    val imeVisible = rememberImeVisible()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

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

    // 뒤로가기를 "운동 끝"으로 읽지 않는다. 나중에 이어서 하려고 잠깐 나가는 경우가 더 많다.
    BackHandler { showLeaveDialog = true }

    val workout = state.workout
    val appliedValues by viewModel.appliedValues.collectAsStateWithLifecycle()
    var fiveThreeOneFor by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = workout?.displayName ?: "운동",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // 경과 시간이 이 화면의 제목이다. 숫자 폭을 맞춰 초가 바뀌어도 흔들리지 않는다.
                        Text(
                            text = formatDuration(state.elapsedSeconds),
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp, lineHeight = 32.sp),
                        )
                    }
                },
                actions = {
                    if (restTimer.visible && imeVisible) {
                        RestTimerChip(
                            state = restTimer,
                            onClick = {
                                focusManager.clearFocus()
                                keyboard?.hide()
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    HealthOutlinedButton(
                        onClick = { showFinishDialog = true },
                        compact = true,
                        modifier = Modifier.padding(end = 12.dp),
                    ) { Text("운동 종료") }
                },
            )
        },
        bottomBar = {
            if (restTimer.visible && !imeVisible) {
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
                .contentAboveKeyboard(padding),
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
                    guideExpanded = state.settings.exerciseGuideExpanded,
                    onToggleGuide = viewModel::setGuideExpanded,
                    appliedValues = appliedValues,
                    onApplySuggestion = { viewModel.applySuggestion(record.id, it) },
                    fiveThreeOne = state.settings.fiveThreeOnePlans[record.exercise.name],
                    isFiveThreeOneLift = FiveThreeOne.isMainLift(workout?.routineName, record.exercise),
                    workoutId = workout?.id ?: 0L,
                    onOpenFiveThreeOne = { fiveThreeOneFor = record.id },
                    onValuesChange = viewModel::updateSetValues,
                    onToggleCompleted = { set, weightKg, reps, duration ->
                        viewModel.toggleSetCompleted(set, weightKg, reps, duration, record.restSeconds)
                    },
                    onSetTypeChange = viewModel::setSetType,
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

            if (records.isEmpty() && !state.loading) {
                item {
                    // 루틴 없이 시작하면 이 화면이 비어 있다. 무엇을 해야 하는지 말하고 길을 하나만 보여 준다.
                    EmptyMessage(
                        title = "아직 담은 종목이 없습니다",
                        description = "종목을 추가하면 세트를 기록할 수 있습니다.",
                    )
                }
            }

            item {
                // 비어 있을 때는 이 화면에서 할 일이 이것 하나라 주황으로, 종목이 있으면 세트 기록이 주인공이라 테두리만.
                if (records.isEmpty()) {
                    HealthButton(
                        onClick = { showPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("종목 추가")
                    }
                } else {
                    HealthOutlinedButton(
                        onClick = { showPicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("종목 추가")
                    }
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
                // 만들어 담은 뒤에도 시트를 닫지 않는다. 이어서 다른 종목을 더 담을 수 있다.
                viewModel.createAndAddExercise(name, category, bodyPart, trackingType)
            },
            onDismiss = { showPicker = false },
            manager = viewModel.exerciseManager,
            addedCounts = workout?.exercises.orEmpty().groupingBy { it.exercise.id }.eachCount(),
        )
    }

    val fiveThreeOneRecord = workout?.exercises.orEmpty().firstOrNull { it.id == fiveThreeOneFor }
    if (workout != null && fiveThreeOneRecord != null) {
        FiveThreeOneSheet(
            exercise = fiveThreeOneRecord.exercise,
            plan = state.settings.fiveThreeOnePlans[fiveThreeOneRecord.exercise.name],
            workoutId = workout.id,
            unit = state.settings.weightUnit,
            loadInitialTrainingMaxKg = { viewModel.initialTrainingMaxKg(fiveThreeOneRecord.exercise.id) },
            onApply = { trainingMaxKg, week ->
                viewModel.applyFiveThreeOne(fiveThreeOneRecord.id, trainingMaxKg, week)
                fiveThreeOneFor = null
            },
            onStop = {
                viewModel.stopFiveThreeOne(fiveThreeOneRecord.exercise.name)
                fiveThreeOneFor = null
            },
            onDismiss = { fiveThreeOneFor = null },
        )
    }

    if (showLeaveDialog) {
        LeaveWorkoutDialog(
            onContinue = { showLeaveDialog = false },
            onLeaveLater = {
                showLeaveDialog = false
                // 휴식 타이머는 멈추지 않는다. 돌아오면 이어서 보이고, 그사이 끝나면 알림이 울린다.
                onLeave()
            },
            onFinish = {
                showLeaveDialog = false
                showFinishDialog = true
            },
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
            title = "종목을 뺄까요?",
            message = "'${record.exercise.name}'에 완료한 세트 ${record.completedSets.size}개가 있습니다. " +
                "빼면 이 기록도 함께 사라지고 되돌릴 수 없습니다.",
            confirmLabel = "빼기",
            destructive = true,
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
            destructive = true,
            onConfirm = {
                showDiscardDialog = false
                viewModel.discardWorkout()
            },
            onDismiss = { showDiscardDialog = false },
        )
    }
}

/**
 * 뒤로 가기를 눌렀을 때의 선택창. 버튼 이름이 길어("나중에 이어하기") 가로로 놓으면 줄이 바뀌므로 세로로 쌓는다.
 * 기록을 지우는 선택지는 없다. 위에서부터 덜 되돌릴 수 없는 순서로 둔다.
 */
@Composable
private fun LeaveWorkoutDialog(
    onContinue: () -> Unit,
    onLeaveLater: () -> Unit,
    onFinish: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onContinue,
        title = { Text("운동에서 나갈까요?") },
        text = {
            Text("'나중에 이어하기'로 나가면 지금까지의 기록이 그대로 남고, 홈이나 헬스 탭에서 이어서 할 수 있습니다.")
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onContinue) { Text("계속하기") }
                TextButton(onClick = onLeaveLater) { Text("나중에 이어하기") }
                TextButton(onClick = onFinish) { Text("운동 종료") }
            }
        },
    )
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
    guideExpanded: Boolean,
    onToggleGuide: (Boolean) -> Unit,
    appliedValues: Map<Long, AppliedSetValues>,
    onApplySuggestion: (WeightSuggestion) -> Unit,
    fiveThreeOne: FiveThreeOnePlan?,
    isFiveThreeOneLift: Boolean,
    workoutId: Long,
    onOpenFiveThreeOne: () -> Unit,
    onValuesChange: (WorkoutSet, Double, Int, Int) -> Unit,
    onToggleCompleted: (WorkoutSet, Double, Int, Int) -> Unit,
    onSetTypeChange: (WorkoutSet, SetType) -> Unit,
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
                    "쉬지 않고 다음 종목으로"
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
            ExerciseMenu(
                exerciseName = record.exercise.name,
                canLinkWithPrevious = canLinkWithPrevious,
                inSuperset = supersetLabel != null,
                onLinkSuperset = onLinkSuperset,
                onUnlinkSuperset = onUnlinkSuperset,
                onRemoveExercise = onRemoveExercise,
                onOpenFiveThreeOne = onOpenFiveThreeOne
                    .takeIf { record.exercise.trackingType == ExerciseTrackingType.WEIGHT_REPS },
            )
        }

        // 어느 근육을 쓰는지, 어떤 자세인지. 운동 중에는 접어 두고 세트 입력만 볼 수도 있다(접은 상태를 기억한다).
        ExerciseGuidePanel(
            exercise = record.exercise,
            expanded = guideExpanded,
            onToggle = onToggleGuide,
            modifier = Modifier.padding(top = 10.dp),
        )

        LastPerformanceBlock(
            lastSets = lastSets,
            trackingType = record.exercise.trackingType,
            weightUnit = weightUnit,
        )

        // 5/3/1 종목은 정해진 비율을 따르므로 일반 추천 대신 주차 무게를 보여 준다.
        if (fiveThreeOne != null || isFiveThreeOneLift) {
            FiveThreeOneRow(
                plan = fiveThreeOne,
                exercise = record.exercise,
                workoutId = workoutId,
                unit = weightUnit,
                onOpen = onOpenFiveThreeOne,
            )
        } else {
            WeightSuggestionRow(
                record = record,
                lastSets = lastSets,
                unit = weightUnit,
                onApply = onApplySuggestion,
            )
        }

        Spacer(Modifier.height(12.dp))

        record.sets.forEachIndexed { index, set ->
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
                onSetTypeChange = { type -> onSetTypeChange(set, type) },
                onRemove = { onRemoveSet(set.id) },
                // 같은 순서였던 지난번 세트. 빈 칸에 옅게 보여 준다.
                previousSet = lastSets.getOrNull(index),
                applied = appliedValues[set.id],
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

/**
 * 종목 머리의 더보기 메뉴. 슈퍼셋 묶기와 종목 빼기를 한곳에 모았다.
 *
 * 슈퍼셋 버튼이 모든 종목 아래에 늘 보이면 대부분의 사람이 쓰지 않는 기능이 화면을 차지하고,
 * 휴지통 아이콘은 세트 입력칸 가까이에서 잘못 누르기 쉬웠다.
 */
@Composable
private fun ExerciseMenu(
    exerciseName: String,
    canLinkWithPrevious: Boolean,
    inSuperset: Boolean,
    onLinkSuperset: () -> Unit,
    onUnlinkSuperset: () -> Unit,
    onRemoveExercise: () -> Unit,
    /** null 이면 무게를 쓰지 않는 종목이라 메뉴에 넣지 않는다. */
    onOpenFiveThreeOne: (() -> Unit)?,
) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "$exerciseName 메뉴",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("자세 영상 보기") },
                leadingIcon = { Icon(Icons.Filled.PlayCircle, contentDescription = null) },
                onClick = {
                    open = false
                    openExerciseVideo(context, exerciseName)
                },
            )
            if (onOpenFiveThreeOne != null) {
                DropdownMenuItem(
                    text = { Text("5/3/1 무게 계산") },
                    onClick = {
                        open = false
                        onOpenFiveThreeOne()
                    },
                )
            }
            if (canLinkWithPrevious) {
                DropdownMenuItem(
                    text = { Text("앞 종목과 슈퍼셋으로 묶기") },
                    onClick = {
                        open = false
                        onLinkSuperset()
                    },
                )
            } else if (inSuperset) {
                DropdownMenuItem(
                    text = { Text("슈퍼셋에서 빼기") },
                    onClick = {
                        open = false
                        onUnlinkSuperset()
                    },
                )
            }
            val danger = MaterialTheme.colorScheme.error
            DropdownMenuItem(
                text = { Text("종목 빼기", color = danger) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = danger) },
                onClick = {
                    open = false
                    onRemoveExercise()
                },
            )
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
