package com.windowhyun.health.data.healthconnect

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.windowhyun.health.domain.model.HealthConnectStatus
import com.windowhyun.health.domain.model.HeartRateSummary
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.repository.HealthConnectRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [HealthConnectClient] 로 만든 구현.
 *
 * 연결은 부가 기능이라, 어떤 실패(권한 취소, Health Connect 업데이트 중, 한도 초과)도 운동 기록에
 * 영향을 주지 않도록 여기서 모두 삼킨다. 취소 신호만 그대로 흘려보낸다.
 */
@Singleton
class HealthConnectRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : HealthConnectRepository {

    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    override fun status(): HealthConnectStatus = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.NEEDS_INSTALL
        else -> HealthConnectStatus.UNSUPPORTED
    }

    override val permissions: Set<String> = WRITE_PERMISSIONS + READ_PERMISSIONS

    override suspend fun grantedPermissions(): Set<String> {
        if (status() != HealthConnectStatus.AVAILABLE) return emptySet()
        return safely(emptySet()) { client.permissionController.getGrantedPermissions() }
    }

    override suspend fun canWrite(): Boolean =
        grantedPermissions().contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class))

    override suspend fun writeRun(run: Run): Boolean {
        val granted = grantedPermissions()
        if (!granted.contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class))) return false

        val canWriteRoute = HealthPermission.PERMISSION_WRITE_EXERCISE_ROUTE in granted
        var records = HealthConnectMapper.runRecords(run, withRoute = canWriteRoute).allowedBy(granted)
        if (records.isEmpty()) return false

        if (insert(records)) return true
        // 경로가 이유일 수 있다(경로 권한 · 점 수 제한). 경로 없이 한 번 더 시도한다.
        if (canWriteRoute) {
            records = HealthConnectMapper.runRecords(run, withRoute = false).allowedBy(granted)
            return insert(records)
        }
        return false
    }

    override suspend fun writeWorkout(workout: Workout): Boolean {
        val granted = grantedPermissions()
        if (!granted.contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class))) return false

        val expandedFields = safely(false) {
            client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_EXERCISE_SESSION_IMPROVEMENTS,
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }
        val version = maxOf(System.currentTimeMillis(), (workout.endTime ?: 0L) + 1)
        val records = HealthConnectMapper.workoutRecords(
            workout = workout,
            expandedFields = expandedFields,
            includeSegments = true,
            clientRecordVersion = version,
        ).allowedBy(granted)
        if (insert(records)) return true

        // 기기별 Health Connect 버전이 segment를 거부해도 세션과 메모는 남긴다.
        val fallback = HealthConnectMapper.workoutRecords(
            workout = workout,
            expandedFields = false,
            includeSegments = false,
            clientRecordVersion = version,
        ).allowedBy(granted)
        return insert(fallback)
    }

    override suspend fun deleteRun(runId: Long) {
        deleteByClientIds(
            HealthConnectMapper.runClientIds(runId),
            ExerciseSessionRecord::class,
            DistanceRecord::class,
            StepsRecord::class,
            ActiveCaloriesBurnedRecord::class,
        )
    }

    override suspend fun deleteWorkout(workoutId: Long) {
        deleteByClientIds(HealthConnectMapper.workoutClientIds(workoutId), ExerciseSessionRecord::class)
    }

    override suspend fun heartRate(startMillis: Long, endMillis: Long): HeartRateSummary? {
        if (endMillis <= startMillis) return null
        if (!grantedPermissions().contains(HealthPermission.getReadPermission(HeartRateRecord::class))) return null
        return safely(null) {
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(
                        HeartRateRecord.BPM_AVG,
                        HeartRateRecord.BPM_MAX,
                        HeartRateRecord.BPM_MIN,
                    ),
                    timeRangeFilter = TimeRangeFilter.between(
                        Instant.ofEpochMilli(startMillis),
                        Instant.ofEpochMilli(endMillis),
                    ),
                ),
            )
            val average = result[HeartRateRecord.BPM_AVG] ?: return@safely null
            HeartRateSummary(
                averageBpm = average.toInt(),
                maxBpm = (result[HeartRateRecord.BPM_MAX] ?: average).toInt(),
                minBpm = (result[HeartRateRecord.BPM_MIN] ?: average).toInt(),
            )
        }
    }

    override suspend fun latestWeightKg(): Double? {
        if (!grantedPermissions().contains(HealthPermission.getReadPermission(WeightRecord::class))) return null
        return safely(null) {
            client.readRecords(
                ReadRecordsRequest(
                    recordType = WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.before(Instant.now()),
                    ascendingOrder = false,
                    pageSize = 1,
                ),
            ).records.firstOrNull()?.weight?.inKilograms
        }
    }

    private suspend fun insert(records: List<Record>): Boolean {
        if (records.isEmpty()) return false
        return safely(false) {
            client.insertRecords(records)
            true
        }
    }

    private suspend fun deleteByClientIds(
        clientIds: List<String>,
        vararg types: kotlin.reflect.KClass<out Record>,
    ) {
        if (status() != HealthConnectStatus.AVAILABLE) return
        types.forEach { type ->
            safely(Unit) {
                client.deleteRecords(type, recordIdsList = emptyList(), clientRecordIdsList = clientIds)
            }
        }
    }

    /** 권한이 없는 종류의 레코드는 빼고 보낸다. 하나라도 권한이 없으면 전체 요청이 거부되기 때문이다. */
    private fun List<Record>.allowedBy(granted: Set<String>): List<Record> = filter { record ->
        HealthPermission.getWritePermission(record::class) in granted
    }

    private inline fun <T> safely(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        fallback
    }

    companion object {
        /** 끝난 운동을 내보내는 데 쓴다. */
        val WRITE_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(DistanceRecord::class),
            HealthPermission.getWritePermission(StepsRecord::class),
            HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.PERMISSION_WRITE_EXERCISE_ROUTE,
        )

        /** 심박 요약과 체중 가져오기에 쓴다. */
        val READ_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(WeightRecord::class),
        )

        fun requestContract() = PermissionController.createRequestPermissionResultContract()
    }
}
