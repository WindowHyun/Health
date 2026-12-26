package com.windowhyun.health.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.core.util.formatWeight
import com.windowhyun.health.core.util.formatWeightValue
import com.windowhyun.health.domain.model.Exercise
import com.windowhyun.health.domain.model.FiveThreeOne
import com.windowhyun.health.domain.model.FiveThreeOnePlan
import com.windowhyun.health.domain.model.WeightSuggestion
import com.windowhyun.health.domain.model.WorkoutExerciseRecord
import com.windowhyun.health.domain.model.WorkoutSet
import com.windowhyun.health.domain.model.suggestNextWeight
import com.windowhyun.health.ui.components.HealthButton
import com.windowhyun.health.ui.components.HealthOutlinedButton
import com.windowhyun.health.ui.components.StableBottomSheet

/** 한 줄 안내 + 버튼 하나. 세트 입력을 많이 밀어내지 않게 낮게 둔다. */
@Composable
private fun HintRow(title: String, detail: String, action: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HealthOutlinedButton(onClick = onAction, compact = true) { Text(action, Modifier.padding(horizontal = 8.dp)) }
    }
}

/** 지난 기록으로 정한 다음 무게. 넣을 세트가 없으면(다 했거나 이미 넣었으면) 보이지 않는다. */
@Composable
internal fun WeightSuggestionRow(
    record: WorkoutExerciseRecord,
    lastSets: List<WorkoutSet>,
    unit: WeightUnit,
    onApply: (WeightSuggestion) -> Unit,
) {
    val suggestion = remember(lastSets, record.exercise, unit) {
        suggestNextWeight(lastSets, record.exercise, unit)
    } ?: return
    if (suggestion.targets(record.sets).isEmpty()) return
    HintRow(
        title = "추천 ${formatWeight(suggestion.weightKg, unit)} × ${suggestion.reps}회",
        detail = suggestionReason(suggestion, unit),
        action = "넣기",
        onAction = { onApply(suggestion) },
    )
}

internal fun suggestionReason(suggestion: WeightSuggestion, unit: WeightUnit): String = when (suggestion.kind) {
    WeightSuggestion.Kind.INCREASE ->
        "지난번 ${suggestion.reps}회를 모두 채워 ${formatWeight(suggestion.weightKg - suggestion.baseWeightKg, unit)} 올립니다"
    WeightSuggestion.Kind.ADD_REPS -> "지난번 횟수를 모두 채워 1회 늘립니다"
    WeightSuggestion.Kind.HOLD -> "지난번 뒤 세트에서 횟수가 줄어 같은 무게로 다시 채웁니다"
}

@Composable
internal fun FiveThreeOneRow(
    plan: FiveThreeOnePlan?,
    exercise: Exercise,
    workoutId: Long,
    unit: WeightUnit,
    onOpen: () -> Unit,
) {
    if (plan == null) {
        HintRow("5/3/1 무게 계산", "훈련 최대치를 정하면 주차별 무게를 세트에 넣어 줍니다", "계산", onOpen)
        return
    }
    val current = plan.forWorkout(workoutId, exercise, unit)
    val done = plan.appliedWorkoutId == workoutId
    HintRow(
        title = "5/3/1 ${weekLabel(current.week)}" + if (done) " · 넣음" else "",
        detail = FiveThreeOne.sets(current.trainingMaxKg, current.week, unit)
            .joinToString(" · ") { "${formatWeight(it.weightKg, unit)}×${it.repsLabel}" },
        action = if (done) "보기" else "확인",
        onAction = onOpen,
    )
}

private fun weekLabel(week: Int) = if (week == FiveThreeOne.WEEKS) "4주차(디로드)" else "${week}주차"

/** 5/3/1 무게 계산. TM 과 주차를 확인하고 세트에 넣는다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FiveThreeOneSheet(
    exercise: Exercise,
    plan: FiveThreeOnePlan?,
    workoutId: Long,
    unit: WeightUnit,
    loadInitialTrainingMaxKg: suspend () -> Double?,
    onApply: (trainingMaxKg: Double, week: Int) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    val current = remember { plan?.forWorkout(workoutId, exercise, unit) }
    var storedKg by remember { mutableStateOf(current?.trainingMaxKg ?: 0.0) }
    var text by remember { mutableStateOf(current?.let { formatWeightValue(unit.fromKg(it.trainingMaxKg)) }.orEmpty()) }
    var week by remember { mutableIntStateOf(current?.week ?: 1) }
    var fromHistory by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (current != null) return@LaunchedEffect
        val initial = loadInitialTrainingMaxKg() ?: return@LaunchedEffect
        // 불러오는 사이에 직접 적기 시작했으면 덮어쓰지 않는다.
        if (text.isEmpty()) {
            storedKg = initial
            text = formatWeightValue(unit.fromKg(initial))
            fromHistory = true
        }
    }
    val trainingMaxKg = weightKgOf(text, storedKg, unit)

    StableBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("5/3/1 무게 계산", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        exercise.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss) { Text("닫기") }
            }

            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = sanitizeWeightInput(it)
                    fromHistory = false
                },
                label = { Text("훈련 최대치 (TM)") },
                suffix = { Text(unit.label) },
                supportingText = {
                    Text(
                        if (fromHistory) "최근 기록의 예상 1RM 의 90% 로 채웠습니다. 고쳐도 됩니다."
                        else "1RM(한 번 들 수 있는 최대 무게)의 90% 정도로 적습니다.",
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..FiveThreeOne.WEEKS).forEach { number ->
                    FilterChip(
                        selected = week == number,
                        onClick = { week = number },
                        label = { Text(if (number == FiveThreeOne.WEEKS) "디로드" else "${number}주차") },
                    )
                }
            }

            if (trainingMaxKg > 0) {
                FiveThreeOne.sets(trainingMaxKg, week, unit).forEachIndexed { index, set ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}세트 · ${set.percent}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${formatWeight(set.weightKg, unit)} × ${set.repsLabel}회",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                Text(
                    if (week == FiveThreeOne.WEEKS) "디로드는 가볍게 쉬어 가는 주입니다. 다음 주기에는 TM 을 조금 올립니다."
                    else "+ 가 붙은 마지막 세트는 자세가 무너지지 않는 선에서 할 수 있는 만큼 합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HealthButton(
                onClick = { onApply(trainingMaxKg, week) },
                enabled = trainingMaxKg > 0,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("세트에 넣기") }
            if (plan != null) {
                TextButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("이 종목은 5/3/1 그만하기") }
            }
        }
    }
}
