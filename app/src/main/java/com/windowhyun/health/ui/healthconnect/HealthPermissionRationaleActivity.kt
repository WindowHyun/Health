package com.windowhyun.health.ui.healthconnect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.ui.components.HealthButton

/**
 * Health Connect 의 권한 창에서 "데이터를 어떻게 쓰나요?" 를 눌렀을 때 열리는 안내.
 * 앱이 무엇을 보내고 무엇을 읽는지, 그 데이터가 어디로 가는지를 숨김없이 적는다.
 */
class HealthPermissionRationaleActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            HealthTheme(themeMode = ThemeMode.SYSTEM) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .safeDrawingPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text("Health Connect 데이터 사용", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "이 앱은 서버가 없습니다. 모든 기록은 이 기기 안에만 저장되고, " +
                                "Health Connect 로 보낸 데이터도 이 앱이 다른 곳으로 전송하지 않습니다.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text("보내는 데이터", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "끝낸 러닝과 헬스 운동의 시작·종료 시각, 러닝의 거리·걸음 수·소모 칼로리·이동 경로. " +
                                "설정에서 \"운동이 끝나면 자동으로 보내기\" 를 켠 경우에만 보냅니다.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text("읽어 오는 데이터", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "운동 시간 동안의 심박수(평균·최고·최저를 기록 화면에 보여 주기 위해), " +
                                "가장 최근 체중(칼로리 계산에 쓰기 위해, 설정에서 누를 때만).",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "허용은 Health Connect 설정에서 언제든 바꾸거나 취소할 수 있습니다.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        HealthButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text("닫기")
                        }
                    }
                }
            }
        }
    }
}
