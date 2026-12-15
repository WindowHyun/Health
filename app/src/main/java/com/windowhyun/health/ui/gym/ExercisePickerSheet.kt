package com.windowhyun.health.ui.gym

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.windowhyun.health.ui.components.HealthButton
import com.windowhyun.health.ui.components.Hairline
import com.windowhyun.health.ui.components.StableBottomSheet
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.domain.model.Exercise

/**
 * 종목 선택 시트. 부위 필터 + 검색 + 새 종목 추가를 한 화면에서 처리한다.
 *
 * 종목은 "벤치프레스"처럼 하나의 동작이고, 운동은 그 종목들을 하는 한 번의 시간이다.
 * 화면에서도 둘을 섞어 쓰지 않는다(여기는 모두 "종목").
 */
@Composable
fun ExercisePickerSheet(
    exercises: List<Exercise>,
    onPick: (Exercise) -> Unit,
    onCreate: (String, ExerciseCategory, BodyPart, ExerciseTrackingType) -> Unit,
    onDismiss: () -> Unit,
    /** 있으면, 직접 만든 종목 옆에 "수정" 버튼이 생겨 고치거나 지울 수 있다. */
    manager: ExerciseManager? = null,
    /**
     * 이미 담긴 종목과 담은 횟수. 고르면 시트가 닫히지 않으므로, 무엇을 담았는지 목록에서 보여 준다.
     * 여러 종목을 한 번에 담을 수 있어 운동 시작이나 루틴 만들기가 빨라진다.
     */
    addedCounts: Map<Long, Int> = emptyMap(),
) {
    var editing by remember { mutableStateOf<Exercise?>(null) }
    var query by remember { mutableStateOf("") }
    var bodyPartFilter by remember { mutableStateOf<BodyPart?>(null) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf(ExerciseCategory.BARBELL) }
    var newBodyPart by remember { mutableStateOf(BodyPart.CHEST) }
    var newTrackingType by remember { mutableStateOf(ExerciseTrackingType.WEIGHT_REPS) }

    val filtered = exercises.filter { exercise ->
        (bodyPartFilter == null || exercise.bodyPart == bodyPartFilter) &&
            (query.isBlank() || exercise.name.contains(query.trim(), ignoreCase = true))
    }

    StableBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("종목 추가", style = MaterialTheme.typography.headlineSmall)
                    if (addedCounts.isNotEmpty()) {
                        Text(
                            text = "${addedCounts.values.sum()}개 담음 · 계속 골라서 더 담을 수 있습니다",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "닫기", modifier = Modifier.size(18.dp))
                }
            }

            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("종목 검색") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                // 입력한 글자를 한 번에 지울 수 있게 한다(부위 필터와 함께 쓰다 목록이 비면 원인을 찾기 쉽다).
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "검색어 지우기")
                        }
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = bodyPartFilter == null,
                        onClick = { bodyPartFilter = null },
                        label = { Text("전체") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.surface,
                        ),

                    )
                }
                items(BodyPart.entries) { part ->
                    FilterChip(
                        selected = bodyPartFilter == part,
                        onClick = { bodyPartFilter = if (bodyPartFilter == part) null else part },
                        label = { Text(part.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }
            }

            if (creating) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("새 종목 이름") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("부위", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BodyPart.entries) { part ->
                            FilterChip(
                                selected = newBodyPart == part,
                                onClick = { newBodyPart = part },
                                label = { Text(part.label) },
                            )
                        }
                    }
                    Text("종류", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ExerciseCategory.entries) { category ->
                            FilterChip(
                                selected = newCategory == category,
                                onClick = { newCategory = category },
                                label = { Text(category.label) },
                            )
                        }
                    }
                    // 플랭크·월싯 같은 시간 종목, 맨몸 종목을 직접 만들 수 있게 한다.
                    Text("기록 방식", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ExerciseTrackingType.entries) { type ->
                            FilterChip(
                                selected = newTrackingType == type,
                                onClick = { newTrackingType = type },
                                label = { Text(type.label) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthButton(
                            onClick = {
                                onCreate(newName, newCategory, newBodyPart, newTrackingType)
                                newName = ""
                                creating = false
                                // 방금 만든 종목이 목록에서 걸러져 안 보이지 않게 필터를 푼다.
                                query = ""
                                bodyPartFilter = null
                            },
                            enabled = newName.isNotBlank(),
                            compact = true,
                        ) { Text("만들고 담기") }
                        TextButton(onClick = { creating = false }) { Text("취소") }
                    }
                }
            } else {
                TextButton(onClick = { creating = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("목록에 없는 종목 직접 추가", modifier = Modifier.padding(start = 4.dp))
                }
            }

            Hairline()

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
            ) {
                items(filtered, key = { it.id }) { exercise ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(exercise) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = exercise.bodyPart.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = exercise.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${exercise.bodyPart.label} · ${exercise.category.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val added = addedCounts[exercise.id] ?: 0
                        if (added > 0) {
                            Text(
                                text = if (added == 1) "담음" else "담음 ×$added",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.surface,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                        } else {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(32.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .padding(6.dp),
                            )
                        }
                        if (manager != null && !exercise.isBuiltIn) {
                            TextButton(onClick = { editing = exercise }) { Text("수정") }
                        }
                    }
                    Hairline()
                }
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "검색 결과가 없습니다.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
            }
        }

        // 맨 아래에 고정된 완료 버튼. 목록을 아무리 내려도 바로 닫을 수 있다.
        val total = addedCounts.values.sum()
        Hairline()
        HealthButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) { Text(if (total > 0) "완료 · ${total}개 담음" else "완료") }
    }

    val target = editing
    if (target != null && manager != null) {
        ExerciseEditDialog(exercise = target, manager = manager, onDismiss = { editing = null })
    }
}
