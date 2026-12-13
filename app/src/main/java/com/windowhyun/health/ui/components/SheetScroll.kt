package com.windowhyun.health.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity

/**
 * 하단 시트 안의 목록이 쓰고 남은 스크롤을 시트로 넘기지 않는다.
 *
 * 하단 시트는 안쪽 목록이 더 못 내려갈 때(맨 위) 남은 아래 방향 스크롤을 받아 시트 전체를 끌어 내린다.
 * 그러면 목록을 위아래로 쓸다가 맨 위에서 한 번 더 내리는 순간 목록이 아니라 시트 전체가 아래로 끌려가고, 놓으면 닫혀 버린다.
 * 목록 바로 위에서 남은 스크롤(과 플링)을 모두 먹어서 시트까지 올라가지 않게 한다.
 * 시트 머리(제목 줄)를 끌어서 닫는 동작은 그대로 남는다.
 */
fun Modifier.keepSheetFromDragging(): Modifier = nestedScroll(ConsumeRemainingScroll)

private object ConsumeRemainingScroll : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}
