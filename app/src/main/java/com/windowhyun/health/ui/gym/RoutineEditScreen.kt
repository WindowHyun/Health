package com.windowhyun.health.ui.gym

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import com.windowhyun.health.ui.components.ConfirmDialog
import com.windowhyun.health.ui.components.SectionLabel
import com.windowhyun.health.ui.components.imeAboveNavigationBar
import com.windowhyun.health.ui.components.HealthOutlinedButton
import com.windowhyun.health.ui.components.HealthButton
import com.windowhyun.health.ui.components.Hairline
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.domain.model.RoutineItem
import com.windowhyun.health.domain.usecase.SupersetGroups
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** 루틴 생성/수정 화면. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditScreen(
    onDone: () -> Unit,
    viewModel: RoutineEditViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val defaultRestSeconds by viewModel.defaultRestSeconds.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    // 저장을 눌렀는데 채우지 않은 것이 있으면 그 자리에 이유를 보여 준다.
    var showErrors by remember { mutableStateOf(false) }
    val nameMissing = state.name.isBlank()
    val itemsMissing = state.items.isEmpty()

    LaunchedEffect(state.saved) {
        if (state.saved) onDone()
    }

    // 이름과 운동을 한참 채운 뒤 뒤로 가기를 잘못 눌러도 통째로 사라지지 않게 한 번 묻는다.
    val requestLeave: () -> Unit = {
        if (viewModel.hasUnsavedChanges()) {
            showLeaveDialog = true
        } else {
            onDone()
        }
    }
    BackHandler { requestLeave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "루틴 만들기" else "루틴 수정") },
                navigationIcon = {
                    IconButton(onClick = requestLeave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    // 비활성으로 두면 왜 못 누르는지 알 수 없다. 늘 누를 수 있게 하고, 비어 있는 곳에 이유를 보여 준다.
                    HealthButton(
                        onClick = {
                            if (state.canSave) viewModel.save() else showErrors = true
                        },
                        enabled = !state.saving && !state.saved,
                        compact = true,
                        modifier = Modifier.padding(end = 12.dp),
                    ) { Text("저장") }
                },
            )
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
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::setName,
                    label = { Text("루틴 이름 (예: 상체, 하체, 전신 A)") },
                    singleLine = true,
                    isError = showErrors && nameMissing,
                    supportingText = if (showErrors && nameMissing) {
                        { Text("루틴 이름을 입력해 주세요.") }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                )
            }

            item {
                Column(
                    modifier = Modifier.padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SectionLabel("요일 지정 (선택)")
                    Text(
                        text = "지정한 요일에는 홈 화면에 이 루틴이 바로 뜹니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // 일곱 칸을 한 줄에 다 보여 준다(옆으로 밀어야 일 · 토가 나오는 목록은 요일을 놓치기 쉽다).
                    // 칸 사이는 2dp 만 둔다. 360dp 폰에서 칸 폭이 44dp 아래로 내려가지 않는 한계가 이만큼이다
                    // (6dp 면 약 41dp). 칸마다 테두리가 있어서 붙어 있어도 서로 구분된다.
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            DayToggle(
                                label = day.getDisplayName(TextStyle.SHORT, Locale.KOREAN),
                                selected = day in state.scheduledDays,
                                onToggle = { viewModel.toggleDay(day) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("종목 ${state.items.size}개", style = MaterialTheme.typography.titleLarge)
                    HealthOutlinedButton(onClick = { showPicker = true }, compact = true) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("종목 추가")
                    }
                }
            }

            itemsIndexed(state.items, key = { index, item -> "${item.exercise.id}-$index" }) { index, item ->
                RoutineItemCard(
                    index = index,
                    item = item,
                    defaultRestSeconds = defaultRestSeconds,
                    supersetLabel = SupersetGroups.label(state.items.map { it.supersetGroup }, index),
                    canLinkWithPrevious = index > 0 &&
                        !SupersetGroups.isLinkedWithPrevious(state.items.map { it.supersetGroup }, index),
                    onLinkSuperset = { viewModel.linkSuperset(index) },
                    onUnlinkSuperset = { viewModel.unlinkSuperset(index) },
                    isFirst = index == 0,
                    isLast = index == state.items.lastIndex,
                    onMoveUp = { viewModel.moveItem(index, index - 1) },
                    onMoveDown = { viewModel.moveItem(index, index + 1) },
                    onRemove = { viewModel.removeItem(index) },
                    onSetsChange = { delta -> viewModel.changeSets(index, delta) },
                    onRestChange = { rest -> viewModel.changeRestSeconds(index, rest) },
                )
            }

            if (itemsMissing) {
                item {
                    val problem = showErrors
                    Text(
                        text = if (problem) {
                            "종목을 하나 이상 추가해 주세요."
                        } else {
                            "종목을 추가하면 여기에 순서대로 표시됩니다."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showPicker) {
        ExercisePickerSheet(
            exercises = exercises,
            // 고른 뒤에도 시트를 닫지 않는다. 여러 종목을 연달아 담을 수 있다(완료 버튼으로 닫는다).
            onPick = { viewModel.addExercise(it) },
            onCreate = { name, category, bodyPart, trackingType ->
                // 만들어 담은 뒤에도 시트를 닫지 않는다. 이어서 다른 종목을 더 담을 수 있다.
                viewModel.createAndAddExercise(name, category, bodyPart, trackingType)
            },
            onDismiss = { showPicker = false },
            manager = viewModel.exerciseManager,
            addedCounts = state.items.groupingBy { it.exercise.id }.eachCount(),
        )
    }

    if (showLeaveDialog) {
        ConfirmDialog(
            title = "저장하지 않고 나갈까요?",
            message = "작성 중인 루틴이 저장되지 않고 사라집니다.",
            confirmLabel = "나가기",
            dismissLabel = "계속 작성",
            destructive = true,
            onConfirm = {
                showLeaveDialog = false
                onDone()
            },
            onDismiss = { showLeaveDialog = false },
        )
    }
}

@Composable
private fun RoutineItemCard(
    index: Int,
    item: RoutineItem,
    defaultRestSeconds: Int,
    supersetLabel: String?,
    canLinkWithPrevious: Boolean,
    onLinkSuperset: () -> Unit,
    onUnlinkSuperset: () -> Unit,
    isFirst: Boolean,
    isLast: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onSetsChange: (Int) -> Unit,
    onRestChange: (Int?) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Hairline()
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    if (supersetLabel != null) {
                        Text(
                            text = "슈퍼셋 $supersetLabel",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Text(
                        text = item.exercise.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${item.exercise.bodyPart.label} · ${item.exercise.category.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onMoveUp, enabled = !isFirst) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "위로")
                }
                IconButton(onClick = onMoveDown, enabled = !isLast) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "아래로")
                }
                RoutineItemMenu(
                    exerciseName = item.exercise.name,
                    canLinkWithPrevious = canLinkWithPrevious,
                    inSuperset = supersetLabel != null,
                    onLinkSuperset = onLinkSuperset,
                    onUnlinkSuperset = onUnlinkSuperset,
                    onRemove = onRemove,
                )
            }

            // 두 줄이 같은 모양이다: 이름 · [-] 값 · [+]. 값이 버튼 사이에 있어야 누르는 동안 바로 보인다.
            StepperRow(
                label = "기본 세트",
                value = "${item.defaultSets}",
                decreaseDescription = "세트 줄이기",
                increaseDescription = "세트 늘리기",
                onDecrease = { onSetsChange(-1) },
                onIncrease = { onSetsChange(1) },
                modifier = Modifier.padding(top = 4.dp),
            )

            StepperRow(
                label = "휴식 시간",
                value = "${item.restSeconds ?: defaultRestSeconds}초",
                caption = if (item.restSeconds == null) "앱 기본값" else null,
                decreaseDescription = "휴식 줄이기",
                increaseDescription = "휴식 늘리기",
                onDecrease = { onRestChange((item.restSeconds ?: defaultRestSeconds) - 15) },
                onIncrease = { onRestChange((item.restSeconds ?: defaultRestSeconds) + 15) },
                trailing = if (item.restSeconds != null) {
                    { TextButton(onClick = { onRestChange(null) }) { Text("기본값") } }
                } else {
                    null
                },
            )
        }
    }
}

/**
 * "이름 · [-] 값 · [+]" 한 줄. 값은 가운데에 일정한 폭으로 두어 숫자가 바뀌어도 버튼이 움직이지 않는다.
 */
@Composable
private fun StepperRow(
    label: String,
    value: String,
    decreaseDescription: String,
    increaseDescription: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (caption != null) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrease) { Icon(Icons.Filled.Remove, contentDescription = decreaseDescription) }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.defaultMinSize(minWidth = 52.dp),
            )
            IconButton(onClick = onIncrease) { Icon(Icons.Filled.Add, contentDescription = increaseDescription) }
            trailing?.invoke()
        }
    }
}

/**
 * 종목 카드의 더보기 메뉴. 슈퍼셋 묶기와 종목 빼기를 모았다.
 * 휴지통이 위 · 아래 이동 버튼 바로 옆에 있어 잘못 누르기 쉬웠고, 슈퍼셋 버튼은 모든 카드에 늘 보였다.
 */
@Composable
private fun RoutineItemMenu(
    exerciseName: String,
    canLinkWithPrevious: Boolean,
    inSuperset: Boolean,
    onLinkSuperset: () -> Unit,
    onUnlinkSuperset: () -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "$exerciseName 메뉴")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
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
                    onRemove()
                },
            )
        }
    }
}

/**
 * 요일 하나. 선택하면 검은 칸에 흰 글씨로 바뀐다(색뿐 아니라 칸이 채워지는 것으로도 구분된다).
 * 화면 읽기 도구에는 "월, 선택함 / 선택 안 함"으로 읽힌다.
 */
@Composable
private fun DayToggle(
    label: String,
    selected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (selected) ink else Color.Transparent)
            .border(1.dp, if (selected) ink else MaterialTheme.colorScheme.outline, shape)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() }),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.surface else ink,
        )
    }
}
