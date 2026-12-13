package com.windowhyun.health.data.healthconnect

import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.Workout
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
     * 끝난 헬스 운동 하나 → 근력 운동 세션. 완료한 세트가 없거나 시간이 0 이하면 빈 목록이다.
     * 세트 · 중량 같은 세부는 Health Connect 에 맞는 표현이 없어 보내지 않는다.
     */
    fun workoutRecords(workout: Workout, zone: ZoneId = ZoneId.systemDefault()): List<Record> {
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
                metadata = metadata(workoutId(workout.id), endMillis),
            ),
        )
    }
}
