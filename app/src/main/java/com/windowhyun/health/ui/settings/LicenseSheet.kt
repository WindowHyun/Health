package com.windowhyun.health.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.windowhyun.health.ui.components.StableBottomSheet

/**
 * 앱에 그대로 담아 배포하는 외부 자료(그림 · 글꼴)와 그 라이선스.
 * 두 라이선스 모두 배포본에 저작권 표시와 전문을 함께 넣으라고 요구한다.
 */
internal enum class BundledLicense(val title: String, val usage: String, private val asset: String) {
    BODY_HIGHLIGHTER("react-body-highlighter", "근육 그림 · MIT License", "react-body-highlighter-MIT.txt"),
    PRETENDARD("Pretendard", "글꼴 · SIL Open Font License 1.1", "Pretendard-OFL.txt"),
    ;

    fun read(context: Context): String =
        context.assets.open("licenses/$asset").bufferedReader().use { it.readText() }
}

/** 라이선스 전문. 법적 문구라 번역하지 않고 원문 그대로 보여 준다. */
@Composable
internal fun LicenseSheet(license: BundledLicense, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = remember(license) { license.read(context) }
    StableBottomSheet(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(license.title, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = license.usage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onDismiss) { Text("닫기") }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}
