package com.windowhyun.health.data.healthconnect

import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.model.WorkoutExerciseRecord
import com.windowhyun.health.domain.model.WorkoutSet
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * 이 앱의 기록을 Health Connect 레코드로 바꾼다. 안드로이드 서비스를 부르지 않는 순수 변환이라
 * JVM 단위 테스트로 확인한다.
 *
 * 기록마다 고정된 clientRecordId 를 붙이므로, 같은 기록을 다시 보내도 새로 쌓이지 않고 한 건으로 남는다.
 * 지울 때도 같은 ID 로 찾는다.
 */
internal object HealthConnectMapper {

    private val device = Device(type = Device.TYPE_PHONE)

    private fun runId(id: Long, part: String) = "health-run-$id-$part"
    private fun workoutId(id: Long) = "health-workout-$id-session"

    /** 지울 때 쓰는, 러닝 하나가 만든 모든 레코드의 clientRecordId. */
    fun runClientIds(runId: Long): List<String> =
        listOf("session", "distance", "steps", "calories").map { runId(runId, it) }

    fun workoutClientIds(workoutId: Long): List<String> = listOf(workoutId(workoutId))

    private fun metadata(clientId: String, version: Long) = Metadata.activelyRecorded(
        device = device,
        clientRecordId = clientId,
        clientRecordVersion = version,
    )

    private fun offsetAt(instant: Instant, zone: ZoneId): ZoneOffset = zone.rules.getOffset(instant)

    /**
     * 끝난 러닝 하나 → 운동 세션 + 거리 + 걸음 + 칼로리.
     * 끝나지 않았거나 시간이 0 이하면 빈 목록이다.
     *
     * @param withRoute 경로(GPS)를 세션에 싣는다. 경로 쓰기 권한이 없으면 false 로 다시 시도한다.
     */
    fun runRecords(run: Run, withRoute: Boolean, zone: ZoneId = ZoneId.systemDefault()): List<Record> {
        val endMillis = run.endTime ?: return emptyList()
        if (endMillis <= run.startTime) return emptyList()
        val start = Instant.ofEpochMilli(run.startTime)
        val end = Instant.ofEpochMilli(endMillis)
        val startOffset = offsetAt(start, zone)
        val endOffset = offsetAt(end, zone)
        val version = endMillis

        val records = mutableListOf<Record>()
        records += ExerciseSessionRecord(
            startTime = start,
            startZoneOffset = startOffset,
            endTime = end,
            endZoneOffset = endOffset,
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            title = "러닝",
            exerciseRoute = if (withRoute) route(run, start, end) else null,
            metadata = metadata(runId(run.id, "session"), version),
        )
        if (run.distanceMeters > 0) {
            records += DistanceRecord(
                startTime = start,
                startZoneOffset = startOffset,
                endTime = end,
                endZoneOffset = endOffset,
                distance = Length.meters(run.distanceMeters),
                metadata = metadata(runId(run.id, "distance"), version),
            )
        }
        if (run.steps > 0) {
            records += StepsRecord(
                startTime = start,
                startZoneOffset = startOffset,
                endTime = end,
                endZoneOffset = endOffset,
                count = run.steps.toLong(),
                metadata = metadata(runId(run.id, "steps"), version),
            )
        }
        if (run.calories > 0) {
            records += ActiveCaloriesBurnedRecord(
                startTime = start,
                startZoneOffset = startOffset,
                endTime = end,
                endZoneOffset = endOffset,
                energy = Energy.kilocalories(run.calories.toDouble()),
                metadata = metadata(runId(run.id, "calories"), version),
            )
        }
        return records
    }

    /** 경로가 세션 시간 안에 있는 점이 둘 이상일 때만 만든다. 시간순으로 정렬한다. */
    private fun route(run: Run, start: Instant, end: Instant): ExerciseRoute? {
        val locations = run.route
            .asSequence()
            .map { it to Instant.ofEpochMilli(it.timestamp) }
            .filter { (_, time) -> !time.isBefore(start) && time.isBefore(end) }
            .sortedBy { (_, time) -> time }
            .map { (point, time) ->
                ExerciseRoute.Location(
                    time = time,
                    latitude = point.latitude.coerceIn(-90.0, 90.0),
                    longitude = point.longitude.coerceIn(-180.0, 180.0),
                    altitude = point.altitude.takeIf { it != 0.0 }?.let { Length.meters(it) },
                )
            }
            .toList()
        return if (locations.size >= 2) ExerciseRoute(locations) else null
    }

    /**
     * 끝난 헬스 운동 하나 → 근력 운동 세션.
     *
     * 완료한 세트마다 [ExerciseSegment]를 만들고, 정확한 종목명과 세트 상세는 notes에도 적는다.
     * 삼성 헬스처럼 segment의 중량·세트 번호를 화면에 보여 주지 않을 수 있는 앱에서도
     * 메모로 확인할 수 있게 하기 위해서다.
     *
     * @param expandedFields 기기가 확장 운동 필드(중량·세트 번호)를 지원하는지 여부.
     *   지원하지 않으면 두 필드만 빼고 종목·반복 횟수는 그대로 보낸다.
     * @param includeSegments segment 포함 전송이 실패했을 때 false로 다시 시도한다.
     * @param clientRecordVersion 같은 기록을 다시 보낼 때 이전 레코드를 덮도록 호출자가 현재 시각 등을 넘긴다.
     */
    fun workoutRecords(
        workout: Workout,
        zone: ZoneId = ZoneId.systemDefault(),
        expandedFields: Boolean = true,
        includeSegments: Boolean = true,
        clientRecordVersion: Long? = null,
    ): List<Record> {
        val endMillis = workout.endTime ?: return emptyList()
        if (endMillis <= workout.startTime || !workout.hasCompletedSets) return emptyList()
        val start = Instant.ofEpochMilli(workout.startTime)
        val end = Instant.ofEpochMilli(endMillis)
        return listOf(
            ExerciseSessionRecord(
                startTime = start,
                startZoneOffset = offsetAt(start, zone),
                endTime = end,
                endZoneOffset = offsetAt(end, zone),
                exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                title = workout.displayName,
                notes = workoutNotes(workout),
                segments = if (includeSegments) {
                    workoutSegments(workout, expandedFields)
                } else {
                    emptyList()
                },
                metadata = metadata(
                    workoutId(workout.id),
                    clientRecordVersion ?: (endMillis + 1),
                ),
            ),
        )
    }

    private data class SegmentEntry(
        val record: WorkoutExerciseRecord,
        val set: WorkoutSet,
        val setIndex: Int,
        val inputOrder: Int,
    )

    private fun workoutSegments(workout: Workout, expandedFields: Boolean): List<ExerciseSegment> {
        val endMillis = workout.endTime ?: return emptyList()
        var inputOrder = 0
        val entries = workout.exercises
            .sortedBy { it.orderIndex }
            .flatMap { record ->
                record.completedSets
                    .sortedBy { it.setNumber }
                    .mapIndexed { setIndex, set ->
                        SegmentEntry(record, set, setIndex, inputOrder++)
                    }
            }
        if (entries.isEmpty()) return emptyList()

        // 슈퍼셋은 종목 순서가 아니라 실제 완료 순서가 수행 순서다. 완료 시각이 없는 옛 기록은
        // 입력 순서를 유지해 뒤쪽에 배치하고, 아래에서 세션 시간을 나눠 보정한다.
        // segment마다 최소 1ms가 필요하므로, 비정상적으로 짧은 세션에서는 만들 수 있는 만큼만 보낸다.
        // 나머지 세트도 notes에는 그대로 남는다.
        val maxSegments = (endMillis - workout.startTime).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        fun validCompletedAt(entry: SegmentEntry): Long? = entry.set.completedAt
            ?.takeIf { it in (workout.startTime + 1)..endMillis }
        val ordered = entries.sortedWith(
            compareBy<SegmentEntry> { validCompletedAt(it) == null }
                .thenBy { validCompletedAt(it) ?: Long.MAX_VALUE }
                .thenBy { it.inputOrder },
        ).take(maxSegments)

        var previousEnd = workout.startTime
        return ordered.mapIndexed { index, entry ->
            val remaining = ordered.size - index - 1
            val latestEnd = endMillis - remaining
            val evenlySpacedEnd = workout.startTime +
                (endMillis - workout.startTime) * (index + 1) / ordered.size
            val desiredEnd = entry.set.completedAt
                ?.takeIf { it in (workout.startTime + 1)..endMillis }
                ?: evenlySpacedEnd
            val segmentEnd = desiredEnd.coerceIn(previousEnd + 1, latestEnd)
            val durationMillis = entry.set.durationSeconds
                .takeIf { entry.record.exercise.trackingType == ExerciseTrackingType.TIME && it > 0 }
                ?.times(1_000L)
            val segmentStart = if (durationMillis != null) {
                maxOf(previousEnd, segmentEnd - durationMillis)
                    .coerceAtMost(segmentEnd - 1)
            } else {
                previousEnd
            }
            previousEnd = segmentEnd

            ExerciseSegment(
                startTime = Instant.ofEpochMilli(segmentStart),
                endTime = Instant.ofEpochMilli(segmentEnd),
                segmentType = segmentType(entry.record),
                repetitions = if (entry.record.exercise.trackingType == ExerciseTrackingType.TIME) {
                    0
                } else {
                    entry.set.reps.coerceAtLeast(0)
                },
                weight = if (expandedFields && entry.set.weightKg > 0) {
                    Mass.kilograms(entry.set.weightKg)
                } else {
                    null
                },
                setIndex = if (expandedFields) entry.setIndex else null,
            )
        }
    }

    /**
     * 앱 종목명을 Health Connect segment 종류로 바꾼다.
     *
     * Health Connect에는 종목 종류가 67개뿐이라 앱의 296개 종목을 모두 구분할 수 없다.
     * 구분할 수 없는 종목은 근력 세션과 호환되는 종류로 보내고, 정확한 이름은 notes에 남긴다.
     */
    internal fun segmentType(record: WorkoutExerciseRecord): Int {
        val name = record.exercise.name.lowercase().replace(" ", "").replace("-", "")
        val mapped = when {
            "플랭크" in name || "plank" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_PLANK
            "벤치프레스" in name || "benchpress" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS
            "데드리프트" in name || "deadlift" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DEADLIFT
            "랫풀다운" in name || "latpulldown" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LAT_PULL_DOWN
            "레그익스텐션" in name || "legextension" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_EXTENSION
            "레그컬" in name || "legcurl" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_CURL
            "카프레이즈" in name || "calfraise" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
            "레그프레스" in name || "legpress" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_PRESS
            "힙쓰러스트" in name || "hipthrust" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_HIP_THRUST
            "백익스텐션" in name || "backextension" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BACK_EXTENSION
            "케틀벨스윙" in name || "kettlebellswing" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_KETTLEBELL_SWING
            "마운틴클라이머" in name || "mountainclimber" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_MOUNTAIN_CLIMBER
            "점핑잭" in name || "jumpingjack" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_JUMPING_JACK
            "줄넘기" in name || "jumprope" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_JUMP_ROPE
            "메디신볼슬램" in name || "볼슬램" in name || "ballslam" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BALL_SLAM
            "덤벨로우" in name || "dumbbellrow" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_ROW
            "덤벨레터럴레이즈" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_LATERAL_RAISE
            "레터럴레이즈" in name || "lateralraise" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LATERAL_RAISE
            "덤벨프론트레이즈" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_FRONT_RAISE
            "프론트레이즈" in name || "frontraise" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_FRONT_RAISE
            "바벨오버헤드프레스" in name || "밀리터리프레스" in name ->
                ExerciseSegment.EXERCISE_SEGMENT_TYPE_BARBELL_SHOULDER_PRESS
            "오버헤드프레스" in name || "숄더프레스" in name || "아놀드프레스" in name ||
                "푸시프레스" in name || "shoulderpress" in name ->
                ExerciseSegment.EXERCISE_SEGMENT_TYPE_SHOULDER_PRESS
            "트라이셉스익스텐션" in name || "스컬크러셔" in name || "푸시다운" in name ->
                ExerciseSegment.EXERCISE_SEGMENT_TYPE_DOUBLE_ARM_TRICEPS_EXTENSION
            "손목컬" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
            "컬" in name || "curl" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_ARM_CURL
            "풀업" in name || "친업" in name || "pullup" in name || "chinup" in name ->
                ExerciseSegment.EXERCISE_SEGMENT_TYPE_PULL_UP
            "런지" in name || "lunge" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LUNGE
            "스쿼트" in name || "squat" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT
            "버피" in name || "burpee" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BURPEE
            "크런치" in name || "crunch" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_CRUNCH
            "레그레이즈" in name || "legraise" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_RAISE
            "싯업" in name || "situp" in name -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_SIT_UP
            else -> null
        }
        if (mapped != null) return mapped

        return when {
            record.exercise.trackingType == ExerciseTrackingType.TIME ->
                ExerciseSegment.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT
            record.exercise.category == ExerciseCategory.BODYWEIGHT ||
                record.exercise.category == ExerciseCategory.CARDIO ->
                ExerciseSegment.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT
            else -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
        }
    }

    private fun workoutNotes(workout: Workout): String {
        val details = workout.exercises
            .sortedBy { it.orderIndex }
            .mapNotNull { record ->
                val sets = record.completedSets.sortedBy { it.setNumber }
                if (sets.isEmpty()) {
                    null
                } else {
                    "${record.exercise.name} " + sets.joinToString(", ") { set ->
                        setNote(record, set)
                    }
                }
            }
            .joinToString("\n")
        val memo = workout.memo?.trim()?.takeIf { it.isNotEmpty() }
        return if (memo == null) details else "$details\n\n메모: $memo"
    }

    private fun setNote(record: WorkoutExerciseRecord, set: WorkoutSet): String {
        val prefix = when (set.setType) {
            SetType.WARMUP -> "(워밍업) "
            SetType.DROP -> "(드롭) "
            SetType.FAILURE -> "(실패) "
            SetType.NORMAL -> ""
        }
        val weight = if (set.weightKg > 0) "${formatWeight(set.weightKg)}kg" else null
        val body = when (record.exercise.trackingType) {
            ExerciseTrackingType.TIME -> {
                val duration = if (set.durationSeconds > 0) "${set.durationSeconds}초" else "완료"
                if (weight == null) duration else "$weight×$duration"
            }
            ExerciseTrackingType.REPS_ONLY,
            ExerciseTrackingType.WEIGHT_REPS,
            -> if (weight == null) "${set.reps.coerceAtLeast(0)}회" else "$weight×${set.reps.coerceAtLeast(0)}"
        }
        return prefix + body
    }

    private fun formatWeight(weightKg: Double): String =
        BigDecimal.valueOf(weightKg).stripTrailingZeros().toPlainString()

}
