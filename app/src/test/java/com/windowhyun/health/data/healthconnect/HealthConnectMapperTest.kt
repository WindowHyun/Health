package com.windowhyun.health.data.healthconnect

import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.RunPoint
import com.windowhyun.health.domain.model.Workout
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HealthConnectMapperTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val start = 1_700_000_000_000L
    private val end = start + 30 * 60_000L

    private fun run(
        id: Long = 7,
        endTime: Long? = end,
        distance: Double = 5_000.0,
        steps: Int = 5_400,
        calories: Int = 320,
        route: List<RunPoint> = emptyList(),
    ) = Run(
        id = id,
        date = LocalDate.of(2023, 11, 15),
        startTime = start,
        endTime = endTime,
        durationSeconds = 1800,
        distanceMeters = distance,
        steps = steps,
        calories = calories,
        route = route,
    )

    private fun point(offsetSeconds: Long, lat: Double = 37.5, lon: Double = 127.0) = RunPoint(
        latitude = lat,
        longitude = lon,
        altitude = 12.0,
        timestamp = start + offsetSeconds * 1000,
        isSegmentStart = false,
    )

    @Test
    fun `a finished run becomes session distance steps and calories`() {
        val records = HealthConnectMapper.runRecords(run(), withRoute = false, zone = zone)

        assertThat(records.map { it::class }).containsExactly(
            ExerciseSessionRecord::class,
            DistanceRecord::class,
            StepsRecord::class,
            ActiveCaloriesBurnedRecord::class,
        )
        val session = records.filterIsInstance<ExerciseSessionRecord>().single()
        assertThat(session.exerciseType).isEqualTo(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING)
        assertThat(session.startTime.toEpochMilli()).isEqualTo(start)
        assertThat(session.endTime.toEpochMilli()).isEqualTo(end)
        assertThat(records.filterIsInstance<DistanceRecord>().single().distance.inMeters).isEqualTo(5_000.0)
        assertThat(records.filterIsInstance<StepsRecord>().single().count).isEqualTo(5_400L)
        assertThat(records.filterIsInstance<ActiveCaloriesBurnedRecord>().single().energy.inKilocalories)
            .isEqualTo(320.0)
    }

    @Test
    fun `zero values are left out instead of writing empty records`() {
        val records = HealthConnectMapper.runRecords(
            run(distance = 0.0, steps = 0, calories = 0),
            withRoute = false,
            zone = zone,
        )
        assertThat(records.map { it::class }).containsExactly(ExerciseSessionRecord::class)
    }

    @Test
    fun `an unfinished or zero length run writes nothing`() {
        assertThat(HealthConnectMapper.runRecords(run(endTime = null), false, zone)).isEmpty()
        assertThat(HealthConnectMapper.runRecords(run(endTime = start), false, zone)).isEmpty()
    }

    @Test
    fun `the same run always gets the same client ids so a resend overwrites`() {
        val ids1 = HealthConnectMapper.runRecords(run(), false, zone).map { it.metadata.clientRecordId }
        val ids2 = HealthConnectMapper.runRecords(run(), false, zone).map { it.metadata.clientRecordId }
        assertThat(ids1).isEqualTo(ids2)
        assertThat(ids1.toSet()).hasSize(ids1.size)
        // 지울 때 쓰는 ID 목록이 쓸 때의 ID 를 모두 포함해야 한다.
        assertThat(HealthConnectMapper.runClientIds(7)).containsAtLeastElementsIn(ids1)
    }

    @Test
    fun `different runs do not share client ids`() {
        val a = HealthConnectMapper.runRecords(run(id = 1), false, zone).map { it.metadata.clientRecordId }
        val b = HealthConnectMapper.runRecords(run(id = 2), false, zone).map { it.metadata.clientRecordId }
        assertThat(a.intersect(b.toSet())).isEmpty()
    }

    @Test
    fun `route is attached only when asked and only with enough points inside the session`() {
        val points = listOf(
            point(-60), // 시작 전: 버린다
            point(10, lat = 37.5001),
            point(5, lat = 37.5000), // 순서가 뒤바뀌어도 시간순으로 정렬한다
            point(30, lat = 37.5002),
            point(10_000), // 끝난 뒤: 버린다
        )
        val withRoute = HealthConnectMapper.runRecords(run(route = points), withRoute = true, zone = zone)
        val session = withRoute.filterIsInstance<ExerciseSessionRecord>().single()
        val route = (session.exerciseRouteResult as ExerciseRouteResult.Data).exerciseRoute.route
        assertThat(route).hasSize(3)
        assertThat(route.map { it.time.toEpochMilli() }).isInOrder()

        val without = HealthConnectMapper.runRecords(run(route = points), withRoute = false, zone = zone)
        assertThat(without.filterIsInstance<ExerciseSessionRecord>().single().exerciseRouteResult)
            .isEqualTo(ExerciseRouteResult.NoData())

        val single = HealthConnectMapper.runRecords(run(route = listOf(point(5))), withRoute = true, zone = zone)
        assertThat(single.filterIsInstance<ExerciseSessionRecord>().single().exerciseRouteResult)
            .isEqualTo(ExerciseRouteResult.NoData())
    }

    @Test
    fun `workout ids are stable and listed for deletion`() {
        assertThat(HealthConnectMapper.workoutClientIds(3)).containsExactly("health-workout-3-session")
    }

    @Test
    fun `a workout without completed sets writes nothing`() {
        val workout = Workout(id = 1, date = LocalDate.of(2023, 11, 15), startTime = start, endTime = end)
        assertThat(HealthConnectMapper.workoutRecords(workout, zone)).isEmpty()
    }
}
