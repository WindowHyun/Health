package com.windowhyun.health.ui.gym

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.windowhyun.health.ui.components.Hairline
import com.windowhyun.health.ui.components.HealthButton
import com.windowhyun.health.ui.components.HealthOutlinedButton
import com.windowhyun.health.ui.components.keepSheetFromDragging
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * 이름난 루틴 템플릿 선택 시트.
 *
 * 하나를 누르면 바로 만들지 않고, 그 템플릿에 어떤 루틴 · 종목이 들어 있는지 **미리보기**를 보여 준다.
 * 거기서 "만들기"를 눌러야 그 프로그램의 루틴이 한 번에 만들어진다(예: PPL 은 푸시/풀/레그 3개가
 * 동시에 생긴다). "취소"는 목록으로 돌아간다. 요일 지정은 하지 않으므로 만든 뒤 루틴 수정에서 붙이면 된다.
 *
 * 목록을 위로 올렸다가 맨 위에서 다시 아래로 쓸 때 목록이 아니라 시트 전체가 끌려 내려가 닫히던 것은
 * [keepSheetFromDragging] 으로 막았다. "닫기" 버튼 · 바깥 영역 · 뒤로 가기로도 닫는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineTemplateSheet(
    onPick: (RoutineTemplates.Template) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var previewing by remember { mutableStateOf<RoutineTemplates.Template?>(null) }
    // 만들기를 누른 뒤 결과가 나올 때까지 버튼을 잠근다(두 번 눌러 루틴이 두 벌 생기지 않게).
    var confirmed by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        val template = previewing
        if (template != null) {
            TemplatePreview(
                template = template,
                confirmed = confirmed,
                onCancel = { previewing = null },
                onConfirm = {
                    confirmed = true
                    onPick(template)
                },
            )
            return@ModalBottomSheet
        }
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "루틴 템플릿",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("닫기") }
            }
            Text(
                text = "이름난 프로그램과 장비 · 목적별 구성을 한 번에 넣습니다. 누르면 들어 있는 종목을 먼저 보여 드립니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            LazyColumn(modifier = Modifier.keepSheetFromDragging()) {
                RoutineTemplates.byCategory.forEach { (category, templates) ->
                    item(key = "category-${category.name}") {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                        )
                    }
                    items(templates, key = { it.id }) { template ->
                        TemplateCard(template = template, onClick = { previewing = template })
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(template: RoutineTemplates.Template, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "들어 있는 종목 미리보기", role = Role.Button, onClick = onClick)
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = template.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = template.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    text = template.days.joinToString(" · ") { it.routineName },
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            // 장식이다. 화면 읽기 도구가 "오른쪽 화살표"라고 읽지 않게 숨긴다.
            Text(
                text = "→",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics { },
            )
        }
    }
}

/**
 * 템플릿 미리보기. 어떤 루틴이 몇 개 만들어지고 각각 어떤 종목 · 몇 세트인지 보여 준다.
 * 아래에 고정된 "취소 / 만들기"로 고른다.
 */
@Composable
private fun TemplatePreview(
    template: RoutineTemplates.Template,
    confirmed: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(text = template.title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = template.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = "루틴 ${template.days.size}개가 만들어집니다.",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
        )

        LazyColumn(modifier = Modifier.weight(1f, fill = false).keepSheetFromDragging()) {
            items(template.days, key = { it.routineName }) { day ->
                Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Hairline()
                    Text(
                        text = day.routineName,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = "종목 ${day.exercises.size}개 · ${day.exercises.sumOf { it.second }}세트",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    day.exercises.forEach { (name, sets) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(text = name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(
                                text = "${sets}세트",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HealthOutlinedButton(onClick = onCancel, enabled = !confirmed, modifier = Modifier.weight(1f)) {
                Text("취소")
            }
            HealthButton(onClick = onConfirm, enabled = !confirmed, modifier = Modifier.weight(1f)) {
                Text("루틴 만들기")
            }
        }
    }
}
