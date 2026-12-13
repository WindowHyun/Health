package com.windowhyun.health.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 하단 막대 자체가 키보드와 함께 올라오게 할 때 쓴다(막대의 아래쪽을 키보드 높이만큼 늘린다).
 *
 * 이 앱은 화면 끝까지 그리는(edge-to-edge) 방식이라 `adjustResize` 가 창 크기를 줄여 주지 않는다.
 * 하단 시스템 막대 높이는 바깥 Scaffold 가 이미 비워 두므로, 키보드 높이에서 그만큼을 뺀다.
 * 키보드가 없으면 아무것도 더하지 않는다.
 *
 * 목록 같은 본문 영역은 [contentAboveKeyboard] 를 쓴다.
 */
@Composable
fun Modifier.imeAboveNavigationBar(): Modifier =
    windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))

/**
 * 앱 틀([com.windowhyun.health.ui.AppFrame])이 화면 칸 아래에 이미 비워 둔 높이.
 * 하단 탭이 없는 전체 화면에서는 시스템 내비게이션 막대 자리다. 틀 밖(미리보기 · 일부 테스트)에서는 0 이다.
 */
val LocalFrameBottomPadding = compositionLocalOf { 0.dp }

/**
 * Scaffold 안쪽 본문(스크롤 영역)의 아래쪽 간격. [padding] 을 적용하고, 키보드가 그 자리를 넘어 덮는 만큼만 더 비운다.
 *
 * 그대로 두면 키보드가 아래쪽 입력칸(세트 · 메모)을 가린다. 키보드 높이를 통째로 더하면 이미 비워 둔 자리가 겹쳐
 * 키보드 위에 빈 칸이 생긴다(휴식 타이머 바가 키보드 뒤에 숨은 채 자리만 차지하던 문제도 같은 원인이었다).
 * 본문 아래에는 이미 두 겹이 비어 있다. 두 겹은 포개지지 않고 쌓인다.
 *
 * - 바깥 앱 틀이 비운 [LocalFrameBottomPadding].
 * - 안쪽 Scaffold 가 준 [padding]: 하단 막대가 있으면 그 높이, 없으면 시스템 내비게이션 막대 높이.
 *
 * 키보드는 그 위로 올라오므로 두 겹의 합을 키보드 높이에서 빼고 모자란 만큼만 더한다. 그래서 키보드가 올라와 있을 때
 * 본문의 아래 끝은 늘 키보드 윗변에 닿고(하단 막대가 아직 남아 있어도 같다), 키보드가 없을 때의 모양은 그대로다.
 * 하단 탭이 없는 전체 화면에서만 쓴다.
 *
 * 합을 한 번에 넘기는 까닭: [consumeWindowInsets] 를 안쪽 padding 용과 내비게이션 막대용으로 두 번 부르면 두 값이
 * 더해지지 않고 큰 쪽 하나만 센다(Robolectric 으로 재 보니 키보드 위에 내비게이션 막대 높이만큼 빈 칸이 남았다).
 * 그래서 두 겹의 합을 만들어 한 번만 넘긴다.
 */
@Composable
fun Modifier.contentAboveKeyboard(padding: PaddingValues): Modifier {
    val reserved = LocalFrameBottomPadding.current + padding.calculateBottomPadding()
    val reservedInsets = remember(reserved) { WindowInsets(bottom = reserved) }
    return padding(padding)
        .consumeWindowInsets(reservedInsets)
        .imePadding()
}

/**
 * 키보드가 올라와 있는가.
 *
 * 키보드가 움직이는 동안 높이가 프레임마다 바뀌므로, 높이를 그대로 읽으면 화면이 계속 다시 그려진다.
 * "보이는가"만 따로 계산해 값이 바뀔 때만 다시 그린다.
 */
@Composable
fun rememberImeVisible(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val visible by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    return visible
}
