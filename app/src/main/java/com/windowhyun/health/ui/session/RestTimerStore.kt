package com.windowhyun.health.ui.session

import javax.inject.Inject
import javax.inject.Singleton

/**
 * 진행 중인 휴식 타이머를 화면 밖에 잠시 맡아 둔다.
 *
 * 타이머는 운동 화면의 ViewModel 이 세는데, 홈 등 다른 화면으로 나가면 그 ViewModel 이 사라져
 * 휴식 중이던 바가 없어졌다(알림은 그대로 울렸다). 끝나는 시각만 여기 적어 두면 돌아왔을 때
 * 남은 시간을 시계에서 다시 계산해 이어서 보여 줄 수 있다. 앱 프로세스 안에서만 유지한다.
 */
@Singleton
class RestTimerStore @Inject constructor() {

    data class Saved(
        val workoutId: Long,
        /** 끝나는 시각(밀리초, 타이머 시계 기준). 일시정지 중에는 의미가 없다. */
        val endsAt: Long,
        /** 일시정지 중 남은 시간(밀리초). */
        val pausedLeftMillis: Long,
        val totalSeconds: Int,
        val paused: Boolean,
    )

    @Volatile
    var saved: Saved? = null
}
