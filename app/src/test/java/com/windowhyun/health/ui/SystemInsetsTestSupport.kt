package com.windowhyun.health.ui

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Robolectric 에는 시스템 막대도 키보드도 없다. 화면 그리는 뷰에 인셋을 직접 보내, 기기에서와 같은 값이
 * 들어온 것처럼 만든다. 값은 픽셀이다. 0 이면 그 막대(키보드)는 없는 것이다.
 *
 * 키보드는 실제처럼 내비게이션 막대 자리까지 덮는 높이로 넣는다(키보드 창은 화면 맨 아래까지 닿는다).
 */
fun AndroidComposeTestRule<*, out ComponentActivity>.dispatchSystemInsets(
    statusBarPx: Int = 0,
    navigationBarPx: Int = 0,
    keyboardPx: Int = 0,
) {
    runOnUiThread {
        val view = requireNotNull(findComposeView(activity.window.decorView)) { "Compose 화면을 찾지 못했습니다" }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBarPx, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationBarPx))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardPx))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboardPx > 0)
            .build()
        ViewCompat.dispatchApplyWindowInsets(view, insets)
    }
    waitForIdle()
}

private fun findComposeView(view: View): View? {
    if (view.javaClass.name.endsWith("AndroidComposeView")) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) findComposeView(view.getChildAt(i))?.let { return it }
    }
    return null
}
