package com.windowhyun.health.ui.healthconnect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.windowhyun.health.domain.model.HeartRateSummary
import com.windowhyun.health.ui.components.StatCard

/**
 * 운동 시간 동안의 심박 요약. Health Connect 에 심박이 없으면 아무것도 그리지 않는다
 * (연결하지 않은 사람에게 빈 칸이나 안내를 계속 보여 주지 않기 위해서다).
 */
@Composable
fun HeartRateStats(summary: HeartRateSummary?, modifier: Modifier = Modifier) {
    if (summary == null) return
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StatCard(label = "평균 심박", value = "${summary.averageBpm}", caption = "bpm", modifier = Modifier.weight(1f))
        StatCard(label = "최고 심박", value = "${summary.maxBpm}", caption = "bpm", modifier = Modifier.weight(1f))
        StatCard(label = "최저 심박", value = "${summary.minBpm}", caption = "bpm", modifier = Modifier.weight(1f))
    }
}
