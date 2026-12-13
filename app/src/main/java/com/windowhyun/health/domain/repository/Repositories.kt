package com.windowhyun.health.domain.repository

import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.PersonalRecord
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.domain.model.AppSettings
import com.windowhyun.health.domain.model.Exercise
import com.windowhyun.health.domain.model.HealthConnectStatus
import com.windowhyun.health.domain.model.HeartRateSummary
import com.windowhyun.health.domain.model.ExerciseHistorySummary
import com.windowhyun.health.domain.model.ExerciseSession
import com.windowhyun.health.domain.model.Routine
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.domain.model.RunLap
import com.windowhyun.health.domain.model.RunPoint
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.model.WorkoutSet
import com.windowhyun.health.domain.model.WorkoutSummary
import com.windowhyun.health.domain.model.ExerciseUsage
import com.windowhyun.health.domain.model.ExerciseEditResult
import com.windowhyun.health.domain.model.ExerciseDeleteResult
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.core.model.ExerciseTrackingType
import kotlinx.coroutines.flow.Flow
import java.io.InputStream
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.LocalDate

interface ExerciseRepository {
    fun observeExercises(): Flow<List<Exercise>>
    fun observeExercisesByBodyPart(bodyPart: BodyPart): Flow<List<Exercise>>
    suspend fun getExercise(id: Long): Exercise?
    suspend fun addExercise(exercise: Exercise): Long
    suspend fun updateExercise(exercise: Exercise)
    suspend fun deleteExercise(exercise: Exercise)

    suspend fun getUsage(id: Long): ExerciseUsage

    /**
     * 직접 만든 종목을 고친다. 기본 종목은 고치지 않고, 기록이 있으면 기록 방식은 바꾸지 않는다.
     * 이름이 겹치면 저장하지 않는다.
     */
    suspend fun editExercise(
        id: Long,
        name: String,
        category: ExerciseCategory,
        bodyPart: BodyPart,
        trackingType: ExerciseTrackingType,
    ): ExerciseEditResult

    /**
     * 직접 만든 종목을 지운다. 운동 기록에 들어 있으면 지우지 않는다(종목을 지우면 그 기록도
     * 같이 지워지기 때문). 루틴에만 들어 있다면 지우고, 루틴에서도 빠진다.
     */
    suspend fun deleteCustomExercise(id: Long): ExerciseDeleteResult
}

interface RoutineRepository {
    fun observeRoutines(): Flow<List<Routine>>
    fun observeRoutine(id: Long): Flow<Routine?>
    fun observeRoutinesForDay(day: DayOfWeek): Flow<List<Routine>>
    suspend fun getRoutine(id: Long): Routine?
    suspend fun saveRoutine(routine: Routine): Long
    suspend fun deleteRoutine(id: Long)
}

interface WorkoutRepository {
    /** 진행 중(종료되지 않은) 세션. */
    fun observeActiveWorkout(): Flow<Workout?>
    fun observeWorkoutDetail(workoutId: Long): Flow<Workout?>
    fun observeRecentWorkouts(limit: Int): Flow<List<Workout>>
    fun observeWorkoutsBetween(from: LocalDate, to: LocalDate): Flow<List<Workout>>
    fun observeWorkoutCountBetween(from: LocalDate, to: LocalDate): Flow<Int>

    /** [date] 이전에 끝난 운동 수. */
    fun observeWorkoutCountBefore(date: LocalDate): Flow<Int>
    fun observeWorkoutDurationBetween(from: LocalDate, to: LocalDate): Flow<Long>

    suspend fun getWorkout(workoutId: Long): Workout?

    /**
     * 루틴으로 세션을 시작한다. 루틴의 운동/세트를 미리 만들어 두고,
     * 지난 기록이 있으면 중량/횟수 기본값으로 채운다.
     * [routineId] 가 null 이면 빈 자유 운동 세션을 만든다.
     */
    suspend fun startWorkout(routineId: Long?): Long

    suspend fun addExerciseToWorkout(workoutId: Long, exerciseId: Long): Long
    suspend fun removeWorkoutExercise(workoutExerciseId: Long)

    /** [workoutExerciseId] 운동을 바로 앞 운동과 슈퍼셋으로 묶는다(이미 묶여 있으면 그대로). */
    suspend fun linkSupersetWithPrevious(workoutExerciseId: Long)

    /** [workoutExerciseId] 운동을 슈퍼셋에서 뺀다. */
    suspend fun unlinkSuperset(workoutExerciseId: Long)

    suspend fun addSet(workoutExerciseId: Long): Long
    suspend fun removeSet(setId: Long)
    suspend fun updateSet(set: WorkoutSet, workoutExerciseId: Long)
    suspend fun setCompleted(
        setId: Long,
        weightKg: Double,
        reps: Int,
        completed: Boolean,
        durationSeconds: Int = 0,
    )

    /** 세트 종류 변경(본세트 · 워밍업 · 드롭 · 실패). */
    suspend fun setSetType(setId: Long, setType: SetType)

    /** 같은 종목을 마지막으로 수행했을 때의 세트들. */
    suspend fun getLastPerformance(exerciseId: Long, excludeWorkoutId: Long): List<WorkoutSet>

    /** 세션을 종료하고 요약을 만든다. 완료되지 않은 세트는 정리한다. */
    suspend fun finishWorkout(workoutId: Long): WorkoutSummary

    /** 세션을 버린다(기록 삭제). */
    suspend fun discardWorkout(workoutId: Long)

    suspend fun updateMemo(workoutId: Long, memo: String?)
    suspend fun deleteWorkout(workoutId: Long)

    /** 해당 종목의 현재 PR 목록. */
    suspend fun getPersonalRecords(exerciseId: Long): List<PersonalRecord>

    /** 특정 세션에서 새로 달성한 PR. */
    fun observeWorkoutRecords(workoutId: Long): Flow<List<PersonalRecord>>

    /** 한 종목의 전체 이력(최신순). 끝난 운동의 완료한 세트만. */
    fun observeExerciseHistory(exerciseId: Long): Flow<List<ExerciseSession>>

    /** 기록이 있는 종목 목록(최근에 한 순). */
    fun observeExercisesWithHistory(): Flow<List<ExerciseHistorySummary>>
}

/** 러닝 개인 기록 비교 결과. */
data class RunPersonalBests(
    val isLongestDistance: Boolean = false,
    val isFastestAveragePace: Boolean = false,
    val previousLongestMeters: Double = 0.0,
    val previousBestPaceSecPerKm: Double? = null,
)

interface RunRepository {
    fun observeRecentRuns(limit: Int): Flow<List<Run>>
    fun observeRunsBetween(from: LocalDate, to: LocalDate): Flow<List<Run>>
    fun observeDistanceBetween(from: LocalDate, to: LocalDate): Flow<Double>

    /** [date] 이전에 끝난 러닝 수. */
    fun observeRunCountBefore(date: LocalDate): Flow<Int>
    fun observeDurationBetween(from: LocalDate, to: LocalDate): Flow<Long>
    suspend fun getRun(id: Long): Run?
    suspend fun saveRun(run: Run): Long
    suspend fun updateMemo(runId: Long, memo: String?)
    suspend fun deleteRun(id: Long)

    // ----- 기록 중 사용하는 증분 저장 -----

    /**
     * 러닝을 시작하며 endTime = null 인 행을 먼저 만든다.
     * 기록 중 위치/Lap 을 계속 붙이기 때문에 앱이 죽어도 데이터가 남는다.
     */
    suspend fun startRun(goalType: RunGoalType, goalValue: Double): Long

    /** 아직 끝나지 않은 러닝(복구용). */
    suspend fun getActiveRun(): Run?

    /**
     * 기록 중이 아닌데 끝나지 않은 채 남은 러닝을 마감한다([excludeRunId] 는 지금 기록 중인 러닝).
     * 마감한 러닝 수를 돌려준다.
     */
    suspend fun closeUnfinishedRuns(excludeRunId: Long): Int

    suspend fun appendRoutePoints(runId: Long, points: List<RunPoint>)

    suspend fun appendLap(runId: Long, lap: RunLap)

    suspend fun updateProgress(
        runId: Long,
        distanceMeters: Double,
        durationSeconds: Long,
        averagePaceSecPerKm: Double,
        bestPaceSecPerKm: Double,
        calories: Int,
        steps: Int,
    )

    /** 러닝을 종료 상태로 만든다. */
    suspend fun finishRun(
        runId: Long,
        endTime: Long,
        distanceMeters: Double,
        durationSeconds: Long,
        averagePaceSecPerKm: Double,
        bestPaceSecPerKm: Double,
        calories: Int,
        steps: Int,
    )

    /** 이번 러닝이 개인 기록을 갱신했는지 확인한다. */
    suspend fun comparePersonalBests(run: Run): RunPersonalBests
}

/**
 * Health Connect(안드로이드 건강 데이터 저장소)와 주고받는 일.
 *
 * 이 앱의 기록이 원본이다. 여기서는 끝난 운동 · 러닝을 내보내고, 심박과 체중을 읽어 올 뿐이다.
 * 같은 기록을 여러 번 보내도 한 건만 남는다(기록마다 고정된 ID 로 덮어쓴다).
 * 모든 함수는 권한이 없거나 Health Connect 가 없으면 예외 대신 "아무것도 안 함"으로 돌아온다.
 */
interface HealthConnectRepository {
    fun status(): HealthConnectStatus

    /** 앱이 요청하는 권한 전부(Health Connect 의 권한 문자열). */
    val permissions: Set<String>

    /** 지금 허용된 권한. */
    suspend fun grantedPermissions(): Set<String>

    /** 쓰기 권한이 하나라도 있는가. 내보내기를 시도할 가치가 있는지 판단한다. */
    suspend fun canWrite(): Boolean

    /** 끝난 러닝을 내보낸다. 보냈으면 true. */
    suspend fun writeRun(run: Run): Boolean

    /** 끝난 헬스 운동을 내보낸다. 보냈으면 true. */
    suspend fun writeWorkout(workout: Workout): Boolean

    suspend fun deleteRun(runId: Long)

    suspend fun deleteWorkout(workoutId: Long)

    /** [startMillis] ~ [endMillis] 의 심박 요약. 권한이 없거나 심박 기록이 없으면 null. */
    suspend fun heartRate(startMillis: Long, endMillis: Long): HeartRateSummary?

    /** Health Connect 에 있는 가장 최근 체중(kg). 없으면 null. */
    suspend fun latestWeightKg(): Double?
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun update(transform: (AppSettings) -> AppSettings)
}

/**
 * 자동 백업을 쓰는 폴더. 안드로이드 파일 선택기(SAF)로 고른 폴더를 가리킨다.
 * 실패하면 사용자에게 그대로 보여 줄 메시지를 담은 예외를 던진다.
 */
interface BackupFolder {
    /** [folderUri] 폴더에 [fileName] 파일을 만들고 [writer] 로 채운다. 도중에 실패하면 반쯤 쓴 파일은 지운다. */
    suspend fun write(folderUri: String, fileName: String, writer: suspend (OutputStream) -> Unit)

    /** 폴더 안 파일 이름들. */
    suspend fun listNames(folderUri: String): List<String>

    suspend fun delete(folderUri: String, fileName: String)
}

/** 백업 파일 한 건의 내용 요약. 내보내기·복원 후 무엇이 오갔는지 알려 준다. */
data class BackupSummary(
    val createdAt: Long = 0,
    val appVersion: String = "",
    val routineCount: Int = 0,
    val customExerciseCount: Int = 0,
    val workoutCount: Int = 0,
    val setCount: Int = 0,
    val runCount: Int = 0,
    /** 연결이 끊어져 버린 행 수. 정상 파일이면 0 이다. */
    val droppedRows: Int = 0,
)

/** 백업 파일을 읽을 수 없을 때. 메시지는 그대로 사용자에게 보여 준다. */
class BackupFormatException(message: String) : Exception(message)

/**
 * 기록 내보내기 / 가져오기.
 *
 * 서버가 없는 앱이라 기기를 바꾸거나 앱을 지우면 기록이 사라진다.
 * 백업 파일이 유일한 복구 수단이다.
 */
interface BackupRepository {

    /** 전체 기록을 JSON 으로 쓴다. */
    suspend fun exportBackup(output: OutputStream): BackupSummary

    /** 백업 파일을 읽어 기존 기록을 **전부 대체**한다. */
    suspend fun restoreBackup(input: InputStream): BackupSummary

    /** 헬스 기록을 세트 단위 CSV 로 쓴다. 반환값은 줄 수(머리글 제외). */
    suspend fun exportWorkoutCsv(output: OutputStream): Int

    /** 러닝 기록을 CSV 로 쓴다. 반환값은 줄 수(머리글 제외). */
    suspend fun exportRunCsv(output: OutputStream): Int
}
