package com.windowhyun.health.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

private const val PREFS = "permission_prompts"
private const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"

/**
 * 알림 권한을 물어야 하는가. Android 13 부터 알림은 권한이 필요하고, 한 번 물은 뒤에는 다시 묻지 않는다.
 * (거절한 사람에게 운동을 시작할 때마다 묻는 것은 방해라서다.)
 */
internal fun shouldAskNotificationPermission(sdkInt: Int, granted: Boolean, alreadyAsked: Boolean): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU && !granted && !alreadyAsked

/**
 * 휴식 타이머 알림을 위해 알림 권한을 한 번만 묻는다.
 *
 * 휴식 타이머는 화면을 끄고 쉬는 동안 알려 주는 것이 목적인데, 권한이 없으면 알림이 뜨지 않는다.
 * 화면에 들어서자마자 시스템 창부터 띄우면 왜 필요한지 모른 채 거절하기 쉽다. 그래서 휴식 타이머가
 * 처음 시작되는 순간([trigger] 가 true 가 될 때) 이유를 한 줄로 알려 주고 묻는다.
 * "나중에"를 눌러도 다시 묻지 않으며, 거절해도 운동 기록과 진동에는 영향이 없다.
 */
@Composable
fun AskNotificationPermissionOnce(trigger: Boolean) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // 화면이 돌아가도 안내창이 사라지지 않게 저장해 둔다(사라지면 다시 묻지 않으므로 안내를 놓친다).
    var showReason by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(trigger) {
        if (!trigger) return@LaunchedEffect
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (shouldAskNotificationPermission(Build.VERSION.SDK_INT, granted, prefs.getBoolean(KEY_NOTIFICATIONS_ASKED, false))) {
            // 먼저 적어 둔다. 창이 뜬 채 화면이 돌아가 다시 그려져도 두 번 묻지 않는다.
            prefs.edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply()
            showReason = true
        }
    }

    if (showReason) {
        ConfirmDialog(
            title = "휴식이 끝나면 알려 드릴까요?",
            message = "화면을 끄고 쉬는 동안에도 휴식이 끝나는 순간 알림으로 알려 드립니다. 허용하지 않아도 운동 기록에는 영향이 없습니다.",
            confirmLabel = "허용하기",
            dismissLabel = "나중에",
            onConfirm = {
                showReason = false
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onDismiss = { showReason = false },
        )
    }
}
