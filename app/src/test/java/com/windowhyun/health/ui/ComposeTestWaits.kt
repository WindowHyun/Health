package com.windowhyun.health.ui

import android.os.Looper
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.Shadows.shadowOf

/**
 * 비동기로 끝나는 일(DB 저장, 화면 이동 등)이 끝날 때까지 기다린다.
 *
 * `Thread.sleep` 이나 `waitUntil` 만으로 기다리면 Robolectric 의 메인 루퍼가 멈춰 있어서,
 * `Dispatchers.Main` 으로 돌아와야 하는 코루틴이 이어지지 못하고 조건이 영영 안 맞는다.
 * 기다리는 동안 메인 루퍼와 Compose 를 계속 돌려 준다. 시간 안에 안 맞으면 테스트를 실패시킨다.
 */
fun ComposeTestRule.awaitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
    val deadline = System.nanoTime() + timeoutMillis * 1_000_000
    while (!condition()) {
        if (System.nanoTime() > deadline) throw AssertionError("${timeoutMillis}ms 안에 기다리던 일이 끝나지 않았습니다.")
        shadowOf(Looper.getMainLooper()).idle()
        waitForIdle()
        Thread.sleep(10)
    }
}
