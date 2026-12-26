package com.windowhyun.health.data.backup

import androidx.room.withTransaction
import com.windowhyun.health.BuildConfig
import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.DistanceUnit
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.data.local.HealthDatabase
import com.windowhyun.health.data.local.dao.BackupDao
import com.windowhyun.health.data.local.entity.ExerciseEntity
import com.windowhyun.health.data.local.entity.PersonalRecordEntity
import com.windowhyun.health.data.local.entity.RoutineEntity
import com.windowhyun.health.data.local.entity.RoutineExerciseEntity
import com.windowhyun.health.data.local.entity.RunEntity
import com.windowhyun.health.data.local.entity.RunLapEntity
import com.windowhyun.health.data.local.entity.RunLocationEntity
import com.windowhyun.health.data.local.entity.WorkoutEntity
import com.windowhyun.health.data.local.entity.WorkoutExerciseEntity
import com.windowhyun.health.data.local.entity.WorkoutSetEntity
import com.windowhyun.health.data.repository.RECOVERED_MEMO
import com.windowhyun.health.data.seed.BuiltInExerciseSeeder
import com.windowhyun.health.di.IoDispatcher
import com.windowhyun.health.domain.model.AppSettings
import com.windowhyun.health.domain.model.ThemeMode
import com.windowhyun.health.domain.repository.BackupFormatException
import com.windowhyun.health.domain.repository.BackupRepository
import com.windowhyun.health.domain.repository.BackupSummary
import com.windowhyun.health.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * JSON 백업과 CSV 내보내기.
 *
 * 복원은 "전부 대체"다. 합치기는 같은 기록이 두 벌로 늘어나기 쉽고, 어느 쪽이
 * 맞는지 사용자가 판단할 방법이 없어서 택하지 않았다. 대신 되돌릴 수 없다는
 * 점을 화면에서 분명히 확인받는다.
 */
@OptIn(ExperimentalSerializationApi::class)
@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val database: HealthDatabase,
    private val backupDao: BackupDao,
    private val settingsRepository: SettingsRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    /** 복원 뒤 빠진 기본 종목을 채운다. 기본값은 "채우지 않음"이라 테스트는 넣은 종목만 본다. */
    private val builtInExerciseSeeder: BuiltInExerciseSeeder = BuiltInExerciseSeeder.None,
) : BackupRepository {

    private val json = Json {
        // 옛 버전 앱이 만든 파일에 모르는 필드가 있어도 읽을 수 있게 한다.
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    override suspend fun exportBackup(output: OutputStream): BackupSummary =
        withContext(ioDispatcher) {
            val settings = settingsRepository.settings.first()
            // 표를 하나씩 따로 읽으면 그 사이에 쓰인 기록이 반쪽만 담긴다(운동 중 세트 추가,
            // 러닝 중 5초마다 저장되는 위치). 부모 없이 담긴 행은 복원할 때 버려지므로
            // 한 트랜잭션에서 읽어 같은 순간의 모습을 담는다.
            val file = database.withTransaction {
                BackupFile(
                    createdAt = System.currentTimeMillis(),
                    appVersion = BuildConfig.VERSION_NAME,
                    settings = settings.toBackup(),
                    exercises = backupDao.allExercises().map { it.toBackup() },
                    routines = backupDao.allRoutines().map { it.toBackup() },
                    routineExercises = backupDao.allRoutineExercises().map { it.toBackup() },
                    workouts = backupDao.allWorkouts().map { it.toBackup() },
                    workoutExercises = backupDao.allWorkoutExercises().map { it.toBackup() },
                    workoutSets = backupDao.allWorkoutSets().map { it.toBackup() },
                    personalRecords = backupDao.allPersonalRecords().map { it.toBackup() },
                    runs = backupDao.allRuns().map { it.toBackup() },
                    runLaps = backupDao.allRunLaps().map { it.toBackup() },
                    runLocations = backupDao.allRunLocations().map { it.toBackup() },
                )
            }
            output.use { json.encodeToStream(file, it) }
            file.summarize()
        }

    override suspend fun restoreBackup(input: InputStream): BackupSummary =
        withContext(ioDispatcher) {
            val file = try {
                input.use { json.decodeFromStream<BackupFile>(it) }
            } catch (e: Exception) {
                throw BackupFormatException(NOT_A_BACKUP)
            }

            if (file.formatVersion > BackupFile.CURRENT_FORMAT_VERSION) {
                throw BackupFormatException(
                    "더 새로운 버전에서 만든 백업입니다(형식 v${file.formatVersion}). " +
                        "앱을 업데이트한 뒤 다시 시도해 주세요.",
                )
            }
            if (file.formatVersion < 1 || file.createdAt <= 0) {
                throw BackupFormatException(NOT_A_BACKUP)
            }
            // 복원은 전부 대체라서, 내용이 없는 파일을 받아들이면 기록만 지우고 끝난다.
            // 이 앱이 만든 백업에는 적어도 기본 종목이 들어 있다.
            if (file.exercises.isEmpty() && file.workouts.isEmpty() && file.runs.isEmpty()) {
                throw BackupFormatException("백업 파일에 기록이 하나도 없습니다. 복원하지 않았습니다.")
            }

            val clean = file.dropOrphans()
            val restored = clean.closeUnfinishedRuns()

            database.withTransaction {
                // 진행 중인 러닝은 몇 초마다 위치를 저장한다. 그 사이 기록을 갈아 끼우면 없는 러닝에
                // 위치를 붙이려다 앱이 죽거나, 같은 번호의 옛 러닝을 지금 러닝 값으로 덮어쓴다.
                // 확인과 교체를 한 트랜잭션에서 해야 그 사이에 시작한 기록도 막는다.
                if (backupDao.countInProgress() > 0) {
                    throw BackupFormatException(
                        "진행 중인 운동이나 러닝이 있어 복원할 수 없습니다. 끝낸 뒤 다시 시도해 주세요.",
                    )
                }

                // 자식부터 지운다. 중간에 실패하면 트랜잭션이 통째로 되돌아간다.
                backupDao.deleteAllRunLocations()
                backupDao.deleteAllRunLaps()
                backupDao.deleteAllRuns()
                backupDao.deleteAllPersonalRecords()
                backupDao.deleteAllWorkoutSets()
                backupDao.deleteAllWorkoutExercises()
                backupDao.deleteAllWorkouts()
                backupDao.deleteAllRoutineExercises()
                backupDao.deleteAllRoutines()
                backupDao.deleteAllExercises()

                // 넣을 때는 부모부터.
                backupDao.insertExercises(restored.exercises.map { it.toEntity() })
                backupDao.insertRoutines(restored.routines.map { it.toEntity() })
                backupDao.insertRoutineExercises(restored.routineExercises.map { it.toEntity() })
                backupDao.insertWorkouts(restored.workouts.map { it.toEntity() })
                backupDao.insertWorkoutExercises(restored.workoutExercises.map { it.toEntity() })
                backupDao.insertWorkoutSets(restored.workoutSets.map { it.toEntity() })
                backupDao.insertPersonalRecords(restored.personalRecords.map { it.toEntity() })
                backupDao.insertRuns(restored.runs.map { it.toEntity() })
                backupDao.insertRunLaps(restored.runLaps.map { it.toEntity() })
                backupDao.insertRunLocations(restored.runLocations.map { it.toEntity() })

                // 옛 버전의 백업에는 그 뒤에 추가된 기본 종목이 없다. 같은 트랜잭션에서 채워야
                // 복원 직후에도 종목 목록과 루틴 템플릿이 온전하다.
                builtInExerciseSeeder.seed(database.openHelper.writableDatabase)
            }

            settingsRepository.update { file.settings.toSettings(it) }

            clean.summarize().copy(
                droppedRows = file.rowCount() - clean.rowCount(),
            )
        }

    override suspend fun exportWorkoutCsv(output: OutputStream): Int =
        withContext(ioDispatcher) {
            val exercises = backupDao.allExercises().associateBy { it.id }
            val workouts = backupDao.allWorkouts().associateBy { it.id }
            val workoutExercises = backupDao.allWorkoutExercises().associateBy { it.id }
            val sets = backupDao.allWorkoutSets()

            var rows = 0
            output.csvWriter { write ->
                write(
                    listOf(
                        "날짜", "루틴", "운동", "부위", "세트", "세트종류",
                        "중량(kg)", "횟수", "시간(초)", "볼륨(kg)", "완료",
                    ),
                )
                sets.sortedWith(compareBy({ it.workoutExerciseId }, { it.setNumber }))
                    .forEach { set ->
                        val we = workoutExercises[set.workoutExerciseId] ?: return@forEach
                        val workout = workouts[we.workoutId] ?: return@forEach
                        val exercise = exercises[we.exerciseId]
                        write(
                            listOf(
                                LocalDate.ofEpochDay(workout.date).toString(),
                                workout.routineName.orEmpty(),
                                exercise?.name.orEmpty(),
                                exercise?.bodyPart?.name.orEmpty(),
                                set.setNumber.toString(),
                                set.setType.name,
                                set.weightKg.toString(),
                                set.reps.toString(),
                                set.durationSeconds.toString(),
                                (set.weightKg * set.reps).toString(),
                                if (set.completed) "Y" else "N",
                            ),
                        )
                        rows++
                    }
            }
            rows
        }

    override suspend fun exportRunCsv(output: OutputStream): Int =
        withContext(ioDispatcher) {
            val runs = backupDao.allRuns()
            var rows = 0
            output.csvWriter { write ->
                write(
                    listOf(
                        "날짜", "시작시각", "거리(m)", "시간(초)", "평균페이스(초/km)",
                        "최고페이스(초/km)", "칼로리", "걸음", "목표", "메모",
                    ),
                )
                runs.sortedBy { it.startTime }.forEach { run ->
                    write(
                        listOf(
                            LocalDate.ofEpochDay(run.date).toString(),
                            run.startTime.toLocalTimeText(),
                            run.distanceMeters.toString(),
                            run.durationSeconds.toString(),
                            run.averagePaceSecPerKm.toString(),
                            run.bestPaceSecPerKm.toString(),
                            run.calories.toString(),
                            run.steps.toString(),
                            run.goalType,
                            run.memo.orEmpty(),
                        ),
                    )
                    rows++
                }
            }
            rows
        }
}

/** 엑셀은 BOM 이 없으면 CSV 를 UTF-8 로 열지 않아 한글이 깨진다. */
private const val BOM = "\uFEFF"

private const val NOT_A_BACKUP = "백업 파일을 읽을 수 없습니다. 이 앱에서 만든 파일인지 확인해 주세요."

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun Long.toLocalTimeText(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(timeFormatter)

/**
 * CSV 를 쓴다.
 *
 * 앞에 BOM 을 붙인다. 엑셀은 BOM 이 없으면 UTF-8 로 열지 않아 한글이 깨진다.
 */
private inline fun OutputStream.csvWriter(body: ((List<String>) -> Unit) -> Unit) {
    bufferedWriter(Charsets.UTF_8).use { writer ->
        writer.write(BOM)
        body { fields ->
            writer.write(fields.joinToString(",") { it.csvEscaped() })
            writer.write("\r\n")
        }
    }
}

/** 쉼표·따옴표·줄바꿈이 들어간 값은 따옴표로 감싸고, 안의 따옴표는 두 번 쓴다. */
private fun String.csvEscaped(): String =
    if (any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
        "\"" + replace("\"", "\"\"") + "\""
    } else {
        this
    }

// ----- 엔티티 <-> 백업 모델 -----

private fun AppSettings.toBackup() = BackupSettings(
    defaultRestSeconds = defaultRestSeconds,
    weightUnit = weightUnit.name,
    distanceUnit = distanceUnit.name,
    vibrationEnabled = vibrationEnabled,
    restTimerAutoStart = restTimerAutoStart,
    autoLapMeters = autoLapMeters,
    bodyWeightKg = bodyWeightKg,
    themeMode = themeMode.name,
    keepScreenOnDuringWorkout = keepScreenOnDuringWorkout,
    runVibrationCues = runVibrationCues,
    autoPauseRun = autoPauseRun,
    fiveThreeOnePlans = fiveThreeOnePlans,
)

/**
 * 백업의 설정을 현재 설정 위에 얹는다.
 * 알 수 없는 값(옛 파일의 지워진 항목 등)은 지금 값을 그대로 둔다.
 */
private fun BackupSettings.toSettings(current: AppSettings) = current.copy(
    defaultRestSeconds = defaultRestSeconds,
    weightUnit = enumOrNull<WeightUnit>(weightUnit) ?: current.weightUnit,
    distanceUnit = enumOrNull<DistanceUnit>(distanceUnit) ?: current.distanceUnit,
    vibrationEnabled = vibrationEnabled,
    restTimerAutoStart = restTimerAutoStart,
    autoLapMeters = autoLapMeters,
    bodyWeightKg = bodyWeightKg,
    themeMode = enumOrNull<ThemeMode>(themeMode) ?: current.themeMode,
    keepScreenOnDuringWorkout = keepScreenOnDuringWorkout,
    runVibrationCues = runVibrationCues,
    autoPauseRun = autoPauseRun,
    fiveThreeOnePlans = fiveThreeOnePlans ?: current.fiveThreeOnePlans,
)

private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
    enumValues<T>().firstOrNull { it.name == name }

private fun ExerciseEntity.toBackup() = BackupExercise(
    id, name, category.name, bodyPart.name, isBuiltIn, defaultRestSeconds, trackingType.name,
)

private fun BackupExercise.toEntity() = ExerciseEntity(
    id = id,
    name = name,
    category = enumOrNull<ExerciseCategory>(category) ?: ExerciseCategory.entries.first(),
    bodyPart = enumOrNull<BodyPart>(bodyPart) ?: BodyPart.entries.first(),
    isBuiltIn = isBuiltIn,
    defaultRestSeconds = defaultRestSeconds,
    trackingType = enumOrNull<ExerciseTrackingType>(trackingType)
        ?: ExerciseTrackingType.WEIGHT_REPS,
)

private fun RoutineEntity.toBackup() =
    BackupRoutine(id, name, scheduledDayMask, createdAt, sortOrder)

private fun BackupRoutine.toEntity() =
    RoutineEntity(id, name, scheduledDayMask, createdAt, sortOrder)

private fun RoutineExerciseEntity.toBackup() =
    BackupRoutineExercise(id, routineId, exerciseId, orderIndex, defaultSets, restSeconds, supersetGroup)

private fun BackupRoutineExercise.toEntity() =
    RoutineExerciseEntity(id, routineId, exerciseId, orderIndex, defaultSets, restSeconds, supersetGroup)

private fun WorkoutEntity.toBackup() =
    BackupWorkout(id, routineId, routineName, date, startTime, endTime, durationSeconds, memo)

private fun BackupWorkout.toEntity() =
    WorkoutEntity(id, routineId, routineName, date, startTime, endTime, durationSeconds, memo)

private fun WorkoutExerciseEntity.toBackup() =
    BackupWorkoutExercise(id, workoutId, exerciseId, orderIndex, restSeconds, supersetGroup)

private fun BackupWorkoutExercise.toEntity() =
    WorkoutExerciseEntity(id, workoutId, exerciseId, orderIndex, restSeconds, supersetGroup)

private fun WorkoutSetEntity.toBackup() = BackupWorkoutSet(
    id, workoutExerciseId, setNumber, weightKg, reps, completed, completedAt,
    durationSeconds, setType.name,
)

private fun BackupWorkoutSet.toEntity() = WorkoutSetEntity(
    id = id,
    workoutExerciseId = workoutExerciseId,
    setNumber = setNumber,
    weightKg = weightKg,
    reps = reps,
    completed = completed,
    completedAt = completedAt,
    durationSeconds = durationSeconds,
    setType = enumOrNull<SetType>(setType) ?: SetType.NORMAL,
)

private fun PersonalRecordEntity.toBackup() = BackupPersonalRecord(
    id, workoutId, exerciseId, type, value, previousValue, reps, weightKg, achievedAt,
)

private fun BackupPersonalRecord.toEntity() = PersonalRecordEntity(
    id, workoutId, exerciseId, type, value, previousValue, reps, weightKg, achievedAt,
)

private fun RunEntity.toBackup() = BackupRun(
    id, date, startTime, endTime, durationSeconds, distanceMeters, averagePaceSecPerKm,
    bestPaceSecPerKm, calories, steps, goalType, goalValue, memo,
)

private fun BackupRun.toEntity() = RunEntity(
    id, date, startTime, endTime, durationSeconds, distanceMeters, averagePaceSecPerKm,
    bestPaceSecPerKm, calories, steps, goalType, goalValue, memo,
)

private fun RunLapEntity.toBackup() =
    BackupRunLap(id, runId, lapNumber, distanceMeters, durationSeconds, paceSecPerKm)

private fun BackupRunLap.toEntity() =
    RunLapEntity(id, runId, lapNumber, distanceMeters, durationSeconds, paceSecPerKm)

private fun RunLocationEntity.toBackup() =
    BackupRunLocation(id, runId, latitude, longitude, altitude, timestamp, isSegmentStart)

private fun BackupRunLocation.toEntity() =
    RunLocationEntity(id, runId, latitude, longitude, altitude, timestamp, isSegmentStart)

// ----- 파일 검사 -----

/**
 * 파일을 DB 제약에 맞게 다듬는다.
 *
 * 파일이 손상되었거나 손으로 고친 경우, 제약 하나만 어겨도 복원 트랜잭션 전체가
 * 되돌아가서 멀쩡한 기록까지 못 살린다. 그래서 넣기 전에 걸러 둔다.
 *
 * - 같은 id 가 두 번 나오면 처음 것만 남긴다(기본키).
 * - 이름이 같은 종목은 하나로 합치고, 그 종목을 가리키던 행은 남긴 쪽으로 옮긴다
 *   (종목 이름은 UNIQUE). 버리면 거기에 딸린 세트까지 사라진다.
 * - 없는 루틴을 가리키는 운동 기록은 루틴 연결만 끊는다. 루틴을 지웠을 때와 같다.
 * - 그 밖에 부모가 없는 행은 버린다.
 */
internal fun BackupFile.dropOrphans(): BackupFile {
    val uniqueExercises = exercises.distinctBy { it.id }
    val keptByName = uniqueExercises.distinctBy { it.name }
    val canonicalIdByName = keptByName.associate { it.name to it.id }
    // 이름이 겹쳐 빠진 종목의 id -> 남긴 종목의 id
    val exerciseIdMap = uniqueExercises.associate { it.id to canonicalIdByName.getValue(it.name) }
    fun Long.exercise(): Long? = exerciseIdMap[this]

    val routines = routines.distinctBy { it.id }
    val workouts = workouts.distinctBy { it.id }
    val runs = runs.distinctBy { it.id }
    val routineIds = routines.map { it.id }.toSet()
    val workoutIds = workouts.map { it.id }.toSet()
    val runIds = runs.map { it.id }.toSet()

    val keptRoutineExercises = routineExercises.distinctBy { it.id }.mapNotNull { row ->
        val exerciseId = row.exerciseId.exercise() ?: return@mapNotNull null
        row.copy(exerciseId = exerciseId).takeIf { it.routineId in routineIds }
    }
    val keptWorkoutExercises = workoutExercises.distinctBy { it.id }.mapNotNull { row ->
        val exerciseId = row.exerciseId.exercise() ?: return@mapNotNull null
        row.copy(exerciseId = exerciseId).takeIf { it.workoutId in workoutIds }
    }
    val workoutExerciseIds = keptWorkoutExercises.map { it.id }.toSet()

    return copy(
        exercises = keptByName,
        routines = routines,
        routineExercises = keptRoutineExercises,
        workouts = workouts.map { workout ->
            if (workout.routineId != null && workout.routineId !in routineIds) {
                workout.copy(routineId = null)
            } else {
                workout
            }
        },
        workoutExercises = keptWorkoutExercises,
        workoutSets = workoutSets.distinctBy { it.id }
            .filter { it.workoutExerciseId in workoutExerciseIds },
        personalRecords = personalRecords.distinctBy { it.id }.mapNotNull { row ->
            val exerciseId = row.exerciseId.exercise() ?: return@mapNotNull null
            row.copy(exerciseId = exerciseId).takeIf { it.workoutId in workoutIds }
        },
        runs = runs,
        runLaps = runLaps.distinctBy { it.id }.filter { it.runId in runIds },
        runLocations = runLocations.distinctBy { it.id }.filter { it.runId in runIds },
    )
}

/**
 * 끝나지 않은 러닝을 마감한다.
 *
 * 러닝 도중 만든 백업에는 끝나지 않은 러닝이 들어 있다. 복원은 진행 중인 기록이 없을 때만 하므로
 * 이 러닝을 이어 갈 방법이 없고, 그대로 넣으면 "진행 중"으로 남아 앱을 다시 켤 때까지 다음 복원을 막는다.
 * 앱이 강제로 종료된 러닝을 마감할 때(RunRepositoryImpl.closeUnfinishedRuns)와 같은 규칙으로 닫는다.
 *
 * 끝나지 않은 운동(헬스)은 건드리지 않는다. 홈에서 이어서 하거나 끝낼 수 있다.
 */
internal fun BackupFile.closeUnfinishedRuns(): BackupFile {
    if (runs.none { it.endTime == null }) return this
    val lastPointByRun = runLocations.groupBy { it.runId }
        .mapValues { (_, points) -> points.maxOf { it.timestamp } }
    val emptyRunIds = mutableSetOf<Long>()
    val closed = runs.mapNotNull { run ->
        if (run.endTime != null) return@mapNotNull run
        val lastPoint = lastPointByRun[run.id]
        // 아무것도 기록되지 않은 러닝은 남길 이유가 없다.
        if (run.distanceMeters <= 0.0 && run.durationSeconds <= 0L && lastPoint == null) {
            emptyRunIds += run.id
            return@mapNotNull null
        }
        val end = if (run.durationSeconds > 0) {
            run.startTime + run.durationSeconds * 1_000
        } else {
            lastPoint ?: run.startTime
        }
        run.copy(endTime = maxOf(end, run.startTime), memo = run.memo ?: RECOVERED_MEMO)
    }
    return copy(runs = closed, runLaps = runLaps.filter { it.runId !in emptyRunIds })
}

internal fun BackupFile.rowCount(): Int =
    exercises.size + routines.size + routineExercises.size + workouts.size +
        workoutExercises.size + workoutSets.size + personalRecords.size +
        runs.size + runLaps.size + runLocations.size

internal fun BackupFile.summarize() = BackupSummary(
    createdAt = createdAt,
    appVersion = appVersion,
    routineCount = routines.size,
    customExerciseCount = exercises.count { !it.isBuiltIn },
    workoutCount = workouts.size,
    setCount = workoutSets.size,
    runCount = runs.size,
)
