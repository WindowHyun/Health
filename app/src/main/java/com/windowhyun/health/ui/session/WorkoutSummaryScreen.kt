package com.windowhyun.health.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import com.windowhyun.health.ui.components.Hairline
import com.windowhyun.health.ui.components.imeAboveNavigationBar
import com.windowhyun.health.ui.components.PersonalRecordsPanel
import com.windowhyun.health.ui.components.rememberImeVisible
import com.windowhyun.health.ui.share.ShareCardSection
import com.windowhyun.health.ui.share.WorkoutCardData
import com.windowhyun.health.ui.share.WorkoutShareCard
import com.windowhyun.health.ui.components.HealthButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * 운동 종료 요약. 새 PR 은 가장 눈에 띄게 보여 준다.
 *
 * 운동 기록은 종료할 때 이미 저장되어 있다. 여기서 남은 일은 메모를 붙이고 닫는 것뿐이라 버튼 이름은 "완료"이고,
 * 긴 화면 맨 아래로 내려가야 보이지 않도록 아래에 고정한다. 라임은 이 버튼 하나만 쓴다(공유는 테두리 버튼).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSummaryScreen(
    onClose: () -> Unit,
    viewModel: WorkoutSummaryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val workout = state.workout

    val close = {
        viewModel.saveMemo()
        onClose()
    }
    BackHandler { close() }

    // 메모를 쓰는 동안은 키보드가 이 막대를 가리고 목록만 밀어 올리므로 접어 둔다.
    val imeVisible = rememberImeVisible()

    Scaffold(
        topBar = { TopAppBar(title = { Text("운동 완료") }) },
        bottomBar = {
            if (!imeVisible) {
                Column(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                    Hairline()
                    HealthButton(
                        onClick = close,
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .height(56.dp),
                    ) { Text("완료") }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imeAboveNavigationBar(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 운동이 끝나면 한 장으로 정리한 카드를 바로 보여 주고, 저장 · 공유할 수 있게 한다.
            if (workout != null) {
                item {
                    val data = remember(workout, state.personalRecords, state.settings.weightUnit) {
                        WorkoutCardData.from(workout, state.personalRecords, state.settings.weightUnit)
                    }
                    ShareCardSection(
                        fileName = "health-workout-${workout.date}",
                        description = "${data.title} ${data.durationText}, 볼륨 ${data.volumeText}, ${data.totalSets}세트",
                        emphasizeShare = false,
                    ) { WorkoutShareCard(data) }
                }
            }

            if (state.personalRecords.isNotEmpty()) {
                item {
                    Text(
                        text = "새로운 개인 기록 ${state.personalRecords.size}개",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                item {
                    PersonalRecordsPanel(records = state.personalRecords, weightUnit = state.settings.weightUnit)
                }
            }

            item {
                OutlinedTextField(
                    value = state.memo,
                    onValueChange = viewModel::setMemo,
                    label = { Text("운동 메모") },
                    placeholder = { Text("예) 벤치 60kg 가벼웠음. 다음엔 62.5kg 도전.") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                )
            }
        }
    }
}
