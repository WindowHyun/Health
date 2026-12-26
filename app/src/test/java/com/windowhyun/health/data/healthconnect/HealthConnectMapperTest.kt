package com.windowhyun.health.data.healthconnect

import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.RunPoint
import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.domain.model.Exercise
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.model.WorkoutExerciseRecord
import com.windowhyun.health.domain.model.WorkoutSet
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

    private fun exercise(
        name: String,
        category: ExerciseCategory = ExerciseCategory.BARBELL,
        trackingType: ExerciseTrackingType = ExerciseTrackingType.WEIGHT_REPS,
    ) = Exercise(
        id = name.hashCode().toLong(),
        name = name,
        category = category,
        bodyPart = BodyPart.FULL_BODY,
        trackingType = trackingType,
    )

    private fun record(
        name: String,
        orderIndex: Int,
        sets: List<WorkoutSet>,
        category: ExerciseCategory = ExerciseCategory.BARBELL,
        trackingType: ExerciseTrackingType = ExerciseTrackingType.WEIGHT_REPS,
    ) = WorkoutExerciseRecord(
        exercise = exercise(name, category, trackingType),
        orderIndex = orderIndex,
        sets = sets,
    )

    private fun set(
        number: Int,
        weightKg: Double,
        reps: Int,
        completedAt: Long? = null,
        setType: SetType = SetType.NORMAL,
        durationSeconds: Int = 0,
    ) = WorkoutSet(
        setNumber = number,
        weightKg = weightKg,
        reps = reps,
        completed = true,
        durationSeconds = durationSeconds,
        setType = setType,
        completedAt = completedAt,
    )

    private fun workout(
        exercises: List<WorkoutExerciseRecord>,
        memo: String? = null,
    ) = Workout(
        id = 3,
        routineName = "상체",
        date = LocalDate.of(2023, 11, 15),
        startTime = start,
        endTime = end,
        memo = memo,
        exercises = exercises,
    )

    @Test
    fun `workout sets become segments and notes with exercise set index and weight`() {
        val session = HealthConnectMapper.workoutRecords(
            workout(
                exercises = listOf(
                    record(
                        name = "벤치프레스",
                        orderIndex = 0,
                        sets = listOf(
                            set(1, 40.0, 10, start + 60_000, SetType.WARMUP),
                            set(2, 62.5, 8, start + 180_000),
                            set(3, 50.0, 12, start + 300_000, SetType.DROP),
                        ),
                    ),
                    record(
                        name = "랫풀다운",
                        orderIndex = 1,
                        category = ExerciseCategory.CABLE,
                        sets = listOf(set(1, 45.0, 12, start + 420_000)),
                    ),
                ),
                memo = "컨디션 좋음",
            ),
            zone = zone,
            clientRecordVersion = 99,
        ).filterIsInstance<ExerciseSessionRecord>().single()

        assertThat(session.segments.map { it.segmentType }).containsExactly(
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_LAT_PULL_DOWN,
        ).inOrder()
        assertThat(session.segments.map { it.setIndex }).containsExactly(0, 1, 2, 0).inOrder()
        assertThat(session.segments.map { it.repetitions }).containsExactly(10, 8, 12, 12).inOrder()
        assertThat(session.segments.map { it.weight?.inKilograms })
            .containsExactly(40.0, 62.5, 50.0, 45.0).inOrder()
        assertThat(session.notes).isEqualTo(
            "벤치프레스 (워밍업) 40kg×10, 62.5kg×8, (드롭) 50kg×12\n" +
                "랫풀다운 45kg×12\n\n메모: 컨디션 좋음",
        )
        assertThat(session.metadata.clientRecordVersion).isEqualTo(99)
    }

    @Test
    fun `unmapped bodyweight and time exercises keep exact notes`() {
        val session = HealthConnectMapper.workoutRecords(
            workout(
                listOf(
                    record(
                        name = "체스트 프레스 머신",
                        orderIndex = 0,
                        category = ExerciseCategory.MACHINE,
                        sets = listOf(set(1, 70.0, 10, start + 60_000)),
                    ),
                    record(
                        name = "푸시업",
                        orderIndex = 1,
                        category = ExerciseCategory.BODYWEIGHT,
                        trackingType = ExerciseTrackingType.REPS_ONLY,
                        sets = listOf(set(1, 0.0, 20, start + 120_000, SetType.FAILURE)),
                    ),
                    record(
                        name = "플랭크",
                        orderIndex = 2,
                        category = ExerciseCategory.BODYWEIGHT,
                        trackingType = ExerciseTrackingType.TIME,
                        sets = listOf(
                            set(1, 10.0, 0, start + 180_000, durationSeconds = 60),
                        ),
                    ),
                ),
            ),
            zone = zone,
        ).filterIsInstance<ExerciseSessionRecord>().single()

        assertThat(session.segments.map { it.segmentType }).containsExactly(
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_PLANK,
        ).inOrder()
        assertThat(session.segments[1].weight).isNull()
        assertThat(session.segments[2].repetitions).isEqualTo(0)
        assertThat(session.segments[2].weight?.inKilograms).isEqualTo(10.0)
        assertThat(session.notes).isEqualTo(
            "체스트 프레스 머신 70kg×10\n푸시업 (실패) 20회\n플랭크 10kg×60초",
        )
    }

    @Test
    fun `unsupported expanded fields omit only weight and set index`() {
        val session = HealthConnectMapper.workoutRecords(
            workout(
                listOf(
                    record(
                        name = "스쿼트",
                        orderIndex = 0,
                        sets = listOf(set(1, 100.0, 5, start + 60_000)),
                    ),
                ),
            ),
            zone = zone,
            expandedFields = false,
        ).filterIsInstance<ExerciseSessionRecord>().single()

        val segment = session.segments.single()
        assertThat(segment.segmentType).isEqualTo(ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT)
        assertThat(segment.repetitions).isEqualTo(5)
        assertThat(segment.weight).isNull()
        assertThat(segment.setIndex).isNull()
        assertThat(session.notes).isEqualTo("스쿼트 100kg×5")
    }

    @Test
    fun `segment fallback keeps session and notes`() {
        val session = HealthConnectMapper.workoutRecords(
            workout(
                listOf(
                    record(
                        name = "데드리프트",
                        orderIndex = 0,
                        sets = listOf(set(1, 140.0, 3, start + 60_000)),
                    ),
                ),
            ),
            zone = zone,
            includeSegments = false,
        ).filterIsInstance<ExerciseSessionRecord>().single()

        assertThat(session.segments).isEmpty()
        assertThat(session.notes).isEqualTo("데드리프트 140kg×3")
    }

    @Test
    fun `segments follow completion order and repair missing or invalid times`() {
        val session = HealthConnectMapper.workoutRecords(
            workout(
                listOf(
                    record(
                        name = "벤치프레스",
                        orderIndex = 0,
                        sets = listOf(
                            set(1, 60.0, 10, start + 300_000),
                            set(2, 60.0, 8, completedAt = null),
                        ),
                    ),
                    record(
                        name = "바벨로우",
                        orderIndex = 1,
                        sets = listOf(
                            set(1, 50.0, 10, start + 120_000),
                            set(2, 50.0, 10, end + 60_000),
                        ),
                    ),
                ),
            ),
            zone = zone,
        ).filterIsInstance<ExerciseSessionRecord>().single()

        // 슈퍼셋처럼 실제로 끝낸 순서대로 segment를 놓는다.
        assertThat(session.segments.map { it.segmentType }).containsExactly(
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS,
            ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING,
        ).inOrder()
        assertThat(session.segments.first().startTime.toEpochMilli()).isEqualTo(start)
        assertThat(session.segments.last().endTime.toEpochMilli()).isAtMost(end)
        session.segments.zipWithNext().forEach { (previous, next) ->
            assertThat(previous.startTime).isLessThan(previous.endTime)
            assertThat(previous.endTime).isAtMost(next.startTime)
            assertThat(next.startTime).isLessThan(next.endTime)
        }
    }
}
