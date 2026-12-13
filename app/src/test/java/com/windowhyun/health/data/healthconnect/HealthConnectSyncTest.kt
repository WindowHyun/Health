package com.windowhyun.health.data.healthconnect

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.data.FakeSettingsRepository
import com.windowhyun.health.data.local.HealthDatabase
import com.windowhyun.health.data.repository.RunRepositoryImpl
import com.windowhyun.health.data.repository.WorkoutRepositoryImpl
import com.windowhyun.health.domain.model.AppSettings
import com.windowhyun.health.domain.model.HealthConnectStatus
import com.windowhyun.health.domain.model.HeartRateSummary
import com.windowhyun.health.domain.model.Run
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.domain.model.Workout
import com.windowhyun.health.domain.repository.HealthConnectRepository
import com.windowhyun.health.openEagerly
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** Health Connect 대신 호출을 기록하는 가짜. */
private class FakeHealthConnect(var canWriteResult: Boolean = true) : HealthConnectRepository {
    val writtenRuns = mutableListOf<Long>()
    val writtenWorkouts = mutableListOf<Long>()
    val deletedRuns = mutableListOf<Long>()
    val deletedWorkouts = mutableListOf<Long>()

    override fun status() = HealthConnectStatus.AVAILABLE
    override val permissions: Set<String> = emptySet()
    override suspend fun grantedPermissions(): Set<String> = emptySet()
    override suspend fun canWrite() = canWriteResult
    override suspend fun writeRun(run: Run): Boolean {
        if (!canWriteResult) return false
        writtenRuns += run.id
        return true
    }

    override suspend fun writeWorkout(workout: Workout): Boolean {
        if (!canWriteResult) return false
        writtenWorkouts += workout.id
        return true
    }

    override suspend fun deleteRun(runId: Long) {
        deletedRuns += runId
    }

    override suspend fun deleteWorkout(workoutId: Long) {
        deletedWorkouts += workoutId
    }

    override suspend fun heartRate(startMillis: Long, endMillis: Long): HeartRateSummary? = null
    override suspend fun latestWeightKg(): Double? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HealthConnectSyncTest {

    private lateinit var db: HealthDatabase
    private lateinit var runs: RunRepositoryImpl
    private lateinit var workouts: WorkoutRepositoryImpl
    private val hc = FakeHealthConnect()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java)
            .allowMainThreadQueries()
            .build()
            .openEagerly()
        runs = RunRepositoryImpl(db.runDao())
        workouts = WorkoutRepositoryImpl(
            workoutDao = db.workoutDao(),
            routineDao = db.routineDao(),
            exerciseDao = db.exerciseDao(),
            personalRecordDao = db.personalRecordDao(),
        )
    }

    @After
    fun tearDown() = db.close()

    private fun TestScope.sync(autoSync: Boolean) = HealthConnectSync(
        healthConnect = hc,
        settings = FakeSettingsRepository(AppSettings(healthConnectAutoSync = autoSync)),
        runs = runs,
        workouts = workouts,
        scope = this,
    )

    private suspend fun finishedRun(): Run {
        val id = runs.startRun(RunGoalType.FREE, 0.0)
        runs.finishRun(id, System.currentTimeMillis() + 60_000, 1_000.0, 300, 300.0, 280.0, 60, 1_200)
        return runs.getRun(id)!!
    }

    @Test
    fun `a finished run is sent only when auto sync is on`() = runTest(StandardTestDispatcher()) {
        val run = finishedRun()

        sync(autoSync = false).syncRun(run)
        advanceUntilIdle()
        assertThat(hc.writtenRuns).isEmpty()

        sync(autoSync = true).syncRun(run)
        advanceUntilIdle()
        assertThat(hc.writtenRuns).containsExactly(run.id)
    }

    @Test
    fun `an unfinished run is never sent`() = runTest(StandardTestDispatcher()) {
        val id = runs.startRun(RunGoalType.FREE, 0.0)
        sync(autoSync = true).syncRun(runs.getRun(id)!!)
        advanceUntilIdle()
        assertThat(hc.writtenRuns).isEmpty()
    }

    @Test
    fun `deleting a record removes it from health connect even with auto sync off`() = runTest(StandardTestDispatcher()) {
        val sync = sync(autoSync = false)
        sync.forgetRun(5)
        sync.forgetWorkout(9)
        advanceUntilIdle()
        assertThat(hc.deletedRuns).containsExactly(5L)
        assertThat(hc.deletedWorkouts).containsExactly(9L)
    }

    @Test
    fun `backfill sends finished runs from the period and counts them`() = runTest(StandardTestDispatcher()) {
        finishedRun()
        finishedRun()
        runs.startRun(RunGoalType.FREE, 0.0) // 끝나지 않은 러닝은 대상이 아니다

        val result = sync(autoSync = false).backfill(days = 30)

        assertThat(result.total).isEqualTo(2)
        assertThat(result.sent).isEqualTo(2)
        assertThat(hc.writtenRuns).hasSize(2)
    }

    @Test
    fun `backfill without write permission sends nothing`() = runTest(StandardTestDispatcher()) {
        finishedRun()
        hc.canWriteResult = false

        val result = sync(autoSync = true).backfill(days = 30)

        assertThat(result.total).isEqualTo(1)
        assertThat(result.sent).isEqualTo(0)
        assertThat(hc.writtenRuns).isEmpty()
    }

    @Test
    fun `backfill ignores records older than the period`() = runTest(StandardTestDispatcher()) {
        finishedRun()
        // 오늘이 한참 뒤라면 방금 만든 러닝은 기간 밖이다.
        val result = sync(autoSync = true).backfill(days = 7, today = LocalDate.now().plusDays(40))
        assertThat(result.total).isEqualTo(0)
    }
}
