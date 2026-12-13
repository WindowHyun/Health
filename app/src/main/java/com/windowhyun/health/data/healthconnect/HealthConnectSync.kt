package com.windowhyun.health.data.healthconnect

import com.windowhyun.health.di.ApplicationScope
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.repository.HealthConnectRepository
import com.windowhyun.health.domain.repository.RunRepository
import com.windowhyun.health.domain.repository.SettingsRepository
import com.windowhyun.health.domain.repository.WorkoutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** [HealthConnectSync.backfill] 의 결과. */
data class HealthConnectBackfillResult(
    /** 대상이 된 기록 수. */
    val total: Int,
    /** Health Connect 로 보낸 기록 수. */
    val sent: Int,
)

/**
 * 운동 기록을 언제 Health Connect 로 보낼지 정한다.
 *
 * - 끝난 러닝 · 운동은 설정에서 자동 보내기를 켰을 때만 보낸다.
 * - 기록을 지우면 보냈던 것도 함께 지운다(자동 보내기를 껐어도. 지운 기록이 남아 있으면 안 된다).
 * - 지난 기록은 [backfill] 로 한꺼번에 보낸다. 기록마다 ID 가 고정되어 있어 여러 번 보내도 중복되지 않는다.
 *
 * 전송은 화면이 닫혀도 끝까지 가야 해서 앱 수명의 스코프에서 돌린다.
 */
@Singleton
class HealthConnectSync @Inject constructor(
    private val healthConnect: HealthConnectRepository,
    private val settings: SettingsRepository,
    private val runs: RunRepository,
    private val workouts: WorkoutRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {

    fun syncRun(run: Run): Job = scope.launch {
        if (run.endTime != null && settings.current().healthConnectAutoSync) healthConnect.writeRun(run)
    }

    fun syncWorkout(workout: Workout): Job = scope.launch {
        if (workout.endTime != null && settings.current().healthConnectAutoSync) healthConnect.writeWorkout(workout)
    }

    fun forgetRun(runId: Long): Job = scope.launch { healthConnect.deleteRun(runId) }

    fun forgetWorkout(workoutId: Long): Job = scope.launch { healthConnect.deleteWorkout(workoutId) }

    /** 최근 [days] 일의 끝난 기록을 모두 보낸다. 권한이 없으면 아무것도 보내지 않고 sent = 0. */
    suspend fun backfill(days: Int, today: LocalDate = LocalDate.now()): HealthConnectBackfillResult {
        val from = today.minusDays(days.toLong())
        val runIds = runs.observeRunsBetween(from, today).first().filter { it.endTime != null }.map { it.id }
        val workoutIds = workouts.observeWorkoutsBetween(from, today).first().filter { it.endTime != null }.map { it.id }
        val total = runIds.size + workoutIds.size
        if (total == 0 || !healthConnect.canWrite()) return HealthConnectBackfillResult(total, 0)

        var sent = 0
        runIds.forEach { id ->
            // 목록에는 경로가 빠져 있을 수 있어 하나씩 다시 읽는다.
            val run = runs.getRun(id) ?: return@forEach
            if (healthConnect.writeRun(run)) sent++
        }
        workoutIds.forEach { id ->
            val workout = workouts.getWorkout(id) ?: return@forEach
            if (healthConnect.writeWorkout(workout)) sent++
        }
        return HealthConnectBackfillResult(total, sent)
    }
}
