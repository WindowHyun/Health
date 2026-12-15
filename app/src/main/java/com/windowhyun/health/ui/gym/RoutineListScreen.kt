package com.windowhyun.health.ui.gym

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import com.windowhyun.health.ui.components.StatusStrip
import com.windowhyun.health.ui.components.SectionLabel
import com.windowhyun.health.ui.components.HealthOutlinedButton
import com.windowhyun.health.ui.components.Hairline
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.domain.model.Routine
import com.windowhyun.health.ui.components.ConfirmDialog
import com.windowhyun.health.ui.components.EmptyMessage
import kotlinx.coroutines.flow.collectLatest
import java.time.format.TextStyle
import java.util.Locale

/**
 * 헬스 탭: 루틴 목록. 여기서 바로 운동을 시작할 수 있다.
 *
 * 주황은 "지금 진행 중인 운동" 띠에만 쓴다. 시작 버튼이 모두 주황이면 어느 것이 중요한지 알 수 없고,
 * 진행 중인 운동이 있을 때는 새로 시작하는 버튼이 전부 막혀 있어서 그 이유를 한 줄로 알려 준다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineListScreen(
    onCreateRoutine: () -> Unit,
    onEditRoutine: (Long) -> Unit,
    onStartWorkout: (Long) -> Unit,
    viewModel: RoutineListViewModel = hiltViewModel(),
    templateViewModel: RoutineTemplateViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var routineToDelete by remember { mutableStateOf<Routine?>(null) }
    var showTemplateSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.startedWorkoutId.collectLatest { onStartWorkout(it) }
    }

    LaunchedEffect(Unit) {
        templateViewModel.applied.collectLatest { result ->
            showTemplateSheet = false
            if (result.createdRoutineNames.isEmpty()) {
                snackbarHostState.showSnackbar("루틴을 만들지 못했습니다. 종목이 먼저 있어야 합니다.")
            } else {
                val message = "'${result.template.title}' 추가됨 · ${result.createdRoutineNames.joinToString(", ")}" +
                    if (result.missingExerciseNames.isNotEmpty()) {
                        " (없는 종목 ${result.missingExerciseNames.size}개 제외)"
                    } else {
                        ""
                    }
                // 한 번 눌러 루틴이 여러 개 생기므로, 잘못 눌렀을 때 한 번에 되돌릴 수 있게 한다.
                val outcome = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = "실행 취소",
                    duration = SnackbarDuration.Long,
                )
                if (outcome == SnackbarResult.ActionPerformed) templateViewModel.undo(result)
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("헬스") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateRoutine,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("루틴 만들기") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
        ) {
            if (state.activeWorkout != null) {
                item {
                    StatusStrip(
                        label = "진행 중인 운동",
                        title = state.activeWorkout?.displayName.orEmpty(),
                        action = "이어하기",
                        onClick = viewModel::resumeWorkout,
                    )
                }
                item {
                    Text(
                        text = "진행 중인 운동을 끝내야 새 운동을 시작할 수 있습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 진행 중인 운동이 있으면 "새로 시작"은 할 수 없다. 눌러도 이어하기가 되는 버튼은 두지 않는다.
                    if (state.activeWorkout == null) {
                        HealthOutlinedButton(
                            onClick = { viewModel.startWorkout(null) },
                            compact = true,
                            modifier = Modifier.weight(1f),
                        ) { Text("루틴 없이 시작") }
                    }
                    HealthOutlinedButton(
                        onClick = { showTemplateSheet = true },
                        compact = true,
                        modifier = Modifier.weight(1f),
                    ) { Text("템플릿에서 추가") }
                }
            }

            if (state.routines.isNotEmpty()) {
                item { SectionLabel("내 루틴 ${state.routines.size}개", Modifier.padding(bottom = 10.dp)) }
            }

            if (!state.loading && state.routines.isEmpty()) {
                item {
                    EmptyMessage(
                        title = "루틴이 없습니다",
                        description = "상체 · 하체 · 전신처럼 자주 하는 운동 묶음을 만들어 두면 운동 시작이 한 번의 터치로 끝납니다.",
                    )
                }
            }

            items(state.routines, key = { it.id }) { routine ->
                RoutineCard(
                    routine = routine,
                    startEnabled = state.activeWorkout == null,
                    onStart = { viewModel.startWorkout(routine.id) },
                    onEdit = { onEditRoutine(routine.id) },
                    onDelete = { routineToDelete = routine },
                )
            }
        }
    }

    if (showTemplateSheet) {
        RoutineTemplateSheet(
            onPick = { template -> templateViewModel.applyTemplate(template) },
            onDismiss = { showTemplateSheet = false },
        )
    }

    routineToDelete?.let { routine ->
        ConfirmDialog(
            title = "루틴을 삭제할까요?",
            message = "'${routine.name}' 루틴이 삭제됩니다. 이미 저장된 운동 기록은 남습니다.",
            confirmLabel = "삭제",
            destructive = true,
            onConfirm = {
                viewModel.deleteRoutine(routine.id)
                routineToDelete = null
            },
            onDismiss = { routineToDelete = null },
        )
    }
}

@Composable
private fun RoutineCard(
    routine: Routine,
    startEnabled: Boolean,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = routine.name,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "종목 ${routine.exerciseCount}개 · ${routine.totalSets}세트",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (routine.scheduledDays.isNotEmpty()) {
                        val days = routine.scheduledDays
                            .sortedBy { it.value }
                            .joinToString(" ") { it.getDisplayName(TextStyle.SHORT, Locale.KOREAN) }
                        Text(
                            text = days,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "루틴 수정") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "루틴 삭제") }
            }

            if (routine.items.isNotEmpty()) {
                Text(
                    text = routine.items.joinToString(", ") { it.exercise.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            HealthOutlinedButton(
                onClick = onStart,
                enabled = startEnabled && routine.items.isNotEmpty(),
                compact = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("운동 시작")
            }
        }
    }
}
