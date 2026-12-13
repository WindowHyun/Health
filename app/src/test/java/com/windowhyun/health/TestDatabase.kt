package com.windowhyun.health

import androidx.room.RoomDatabase

/**
 * 메모리 DB 를 만든 스레드에서 바로 연다.
 *
 * Room 은 DB 를 처음 쓰는 순간에 연다. 화면 모델이 읽기를 먼저 시작하면 그 첫 열기가 Room 의 작업 스레드에서
 * 일어나고, 테스트가 끝나 `close()` 를 부르는 때와 겹칠 수 있다. 그러면 열던 쪽은 닫는 쪽의 잠금을, 닫던 쪽은
 * 여는 쪽의 잠금을 기다려 테스트 전체가 멈춘다(멈춘 실행의 스레드 덤프로 확인했다). 미리 열어 두면 그 틈이 없다.
 */
fun <T : RoomDatabase> T.openEagerly(): T = also { it.openHelper.writableDatabase }
