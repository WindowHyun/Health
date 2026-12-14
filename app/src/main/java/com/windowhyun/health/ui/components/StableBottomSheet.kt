package com.windowhyun.health.ui.components

import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/**
 * 아래에서 올라오는 시트. 끌어서 닫는 동작이 **없다**.
 *
 * 머티리얼 하단 시트는 시트 위 어디서든(검색 칸 · 부위 칩 · 목록 위아래 여백, 목록의 맨 위) 아래로 끌면 시트가 내려가
 * 닫힌다. 목록을 쓸다가 손가락이 시트의 다른 부분을 스치기만 해도 "갑자기" 화면이 내려가 버렸다.
 * 이 시트는 "닫기 · 완료" 버튼, 바깥 영역 누르기, 뒤로 가기로만 닫힌다.
 *
 * 창 크기는 화면의 [MAX_HEIGHT_FRACTION] 까지이고, 키보드가 올라오면 그만큼 위로 올라간다.
 */
@Composable
fun StableBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.apply {
                setGravity(Gravity.BOTTOM)
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                setDimAmount(DIM_AMOUNT)
            }
        }
        val maxHeight = (LocalConfiguration.current.screenHeightDp * MAX_HEIGHT_FRACTION).dp
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.navigationBarsPadding().imePadding(), content = content)
        }
    }
}

private const val MAX_HEIGHT_FRACTION = 0.92f
private const val DIM_AMOUNT = 0.32f
