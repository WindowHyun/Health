package com.windowhyun.health.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.data.healthconnect.HealthConnectRepositoryImpl
import com.windowhyun.health.domain.model.HealthConnectStatus
import com.windowhyun.health.ui.components.Hairline

/**
 * 설정의 "건강 연결". Health Connect 가 없으면 설치를 안내하고, 있으면 권한 · 자동 보내기 ·
 * 지난 기록 보내기 · 체중 가져오기를 보여 준다.
 */
@Composable
fun HealthConnectSection(viewModel: HealthConnectViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // "켜기" 를 눌러서 권한 창을 연 것인지. 창이 닫힌 뒤 결과에 따라 켠다.
    var enableAfterPermission by remember { mutableStateOf(false) }

    val requestPermissions = rememberLauncherForActivityResult(HealthConnectRepositoryImpl.requestContract()) {
        viewModel.onPermissionResult(enableAutoSync = enableAfterPermission)
        enableAfterPermission = false
    }

    // Health Connect 설정에서 권한을 바꾸고 돌아올 수 있다.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        when (state.status) {
            HealthConnectStatus.AVAILABLE -> {
                SwitchLine(
                    title = "운동이 끝나면 자동으로 보내기",
                    subtitle = "끝낸 러닝(거리 · 걸음 · 칼로리 · 경로)과 헬스 운동(종목 · 세트 · 중량)을 Health Connect 에 올립니다. " +
                        "다른 건강 앱에서도 볼 수 있습니다.",
                    checked = state.autoSync && state.writeGranted,
                    onCheckedChange = { on ->
                        if (!on) {
                            viewModel.disableAutoSync()
                        } else if (state.writeGranted) {
                            viewModel.onPermissionResult(enableAutoSync = true)
                        } else {
                            enableAfterPermission = true
                            requestPermissions.launch(viewModel.permissions)
                        }
                    },
                )
                if (!state.allGranted) {
                    TextButton(onClick = { requestPermissions.launch(viewModel.permissions) }) {
                        Text("권한 허용하기")
                    }
                    Text(
                        text = permissionSummary(state),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = viewModel::sendPastRecords,
                        enabled = state.writeGranted && !state.working,
                    ) { Text("지난 90일 기록 보내기") }
                    TextButton(
                        onClick = viewModel::importWeight,
                        enabled = state.weightGranted && !state.working,
                    ) { Text("체중 가져오기") }
                }
                Text(
                    text = "러닝과 운동 기록 화면에는 Health Connect 에 있는 심박수(평균 · 최고 · 최저)가 함께 보입니다. " +
                        "워치가 심박을 Health Connect 에 올려 둔 경우에 한합니다. " +
                        "삼성 헬스 등 다른 앱에서는 종목 · 세트 · 중량의 표시 방식이 다를 수 있어 메모에도 함께 적습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HealthConnectStatus.NEEDS_INSTALL, HealthConnectStatus.UNSUPPORTED -> {
                Text(
                    text = "Health Connect 가 없거나 업데이트가 필요합니다. 설치하면 이 앱의 운동을 다른 건강 앱과 주고받을 수 있습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                TextButton(onClick = { openHealthConnectInStore(context) }) { Text("Health Connect 설치 · 업데이트") }
            }
        }

        if (state.working) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        state.error?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Hairline(modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun SwitchLine(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 어떤 권한이 아직 없는지. */
internal fun permissionSummary(state: HealthConnectUiState): String {
    val missing = buildList {
        if (!state.writeGranted) add("운동 기록 쓰기")
        if (!state.heartRateGranted) add("심박수 읽기")
        if (!state.weightGranted) add("체중 읽기")
    }
    return "아직 허용하지 않은 권한: ${missing.joinToString(", ")}"
}

/** 스토어의 Health Connect 페이지를 연다. 스토어 앱이 없으면 웹 주소로 연다. */
private fun openHealthConnectInStore(context: Context) {
    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HEALTH_CONNECT_PACKAGE"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(market)
    } catch (_: ActivityNotFoundException) {
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$HEALTH_CONNECT_PACKAGE"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(web)
        } catch (_: ActivityNotFoundException) {
            // 열 앱이 없다. 안내 문구가 이미 화면에 있다.
        }
    }
}

private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"
