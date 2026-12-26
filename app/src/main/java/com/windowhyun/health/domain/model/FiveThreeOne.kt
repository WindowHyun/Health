package com.windowhyun.health.domain.model

import com.windowhyun.health.core.model.WeightUnit
import kotlinx.serialization.Serializable
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * 한 종목의 5/3/1 진행 상태.
 *
 * 훈련 최대치(TM)는 한 주기(4주) 동안 고정이어야 비율이 맞는다. 그래서 매번 기록에서 다시 계산하지 않고 저장해 둔다.
 */
@Serializable
data class FiveThreeOnePlan(
    val trainingMaxKg: Double,
    /** 1~4. 4주차는 디로드. */
    val week: Int = 1,
    /** 이 주차의 무게를 넣은 운동. 다른 운동에서 다시 열면 다음 주차로 넘어간다. */
    val appliedWorkoutId: Long? = null,
) {
    /** [workoutId] 에서 할 차례. 지난번에 이 주차를 썼으면 다음 주차로, 4주차 뒤에는 TM 을 올려 1주차로 간다. */
    fun forWorkout(workoutId: Long, exercise: Exercise, unit: WeightUnit): FiveThreeOnePlan = when {
        appliedWorkoutId == null || appliedWorkoutId == workoutId -> this
        week < FiveThreeOne.WEEKS -> FiveThreeOnePlan(trainingMaxKg, week + 1)
        else -> FiveThreeOnePlan(
            trainingMaxKg = unit.toKg(unit.fromKg(trainingMaxKg) + FiveThreeOne.cycleIncrement(exercise, unit)),
            week = 1,
        )
    }
}

/** 5/3/1 의 한 세트. [amrap] 이면 적힌 횟수 이상 할 수 있는 만큼 한다("5+"). */
data class FiveThreeOneSet(val percent: Int, val reps: Int, val amrap: Boolean, val weightKg: Double) {
    val repsLabel: String get() = if (amrap) "$reps+" else "$reps"
}

object FiveThreeOne {
    const val WEEKS = 4
    const val SETS = 3

    /** 처음 TM 은 예상 1RM 의 90%. */
    private const val TRAINING_MAX_RATIO = 0.9

    private val mainLifts = setOf("스쿼트", "벤치프레스", "데드리프트", "오버헤드 프레스")

    private val percents = listOf(
        listOf(65, 75, 85),
        listOf(70, 80, 90),
        listOf(75, 85, 95),
        listOf(40, 50, 60),
    )
    private val reps = listOf(listOf(5, 5, 5), listOf(3, 3, 3), listOf(5, 3, 1), listOf(5, 5, 5))

    /** 5/3/1 템플릿으로 만든 루틴의 큰 운동인가. 루틴 이름으로 알아본다. */
    fun isMainLift(routineName: String?, exercise: Exercise): Boolean =
        routineName?.contains("5/3/1") == true && exercise.name in mainLifts

    /** 원판으로 맞출 수 있는 최소 간격(사용자 단위). */
    private fun plateStep(unit: WeightUnit) = if (unit == WeightUnit.KG) 2.5 else 5.0

    /** 한 주기를 마치면 올리는 폭(사용자 단위). 하체 5kg, 상체 2.5kg. */
    fun cycleIncrement(exercise: Exercise, unit: WeightUnit): Double =
        plateStep(unit) * if (isLowerBodyLift(exercise)) 2 else 1

    fun sets(trainingMaxKg: Double, week: Int, unit: WeightUnit): List<FiveThreeOneSet> {
        val index = week.coerceIn(1, WEEKS) - 1
        val step = plateStep(unit)
        return percents[index].zip(reps[index]).mapIndexed { i, (percent, count) ->
            val exact = unit.fromKg(trainingMaxKg) * percent / 100
            FiveThreeOneSet(
                percent = percent,
                reps = count,
                amrap = i == SETS - 1 && week != WEEKS,
                weightKg = unit.toKg((exact / step).roundToLong() * step),
            )
        }
    }

    /** 예상 1RM 에서 정한 처음 TM. 무겁게 잡지 않도록 간격 아래로 내림한다. */
    fun initialTrainingMaxKg(oneRepMaxKg: Double, unit: WeightUnit): Double {
        val step = plateStep(unit)
        // 부동소수 오차로 딱 떨어지는 값이 한 칸 내려가지 않게 아주 조금 더한다.
        return unit.toKg(floor(unit.fromKg(oneRepMaxKg) * TRAINING_MAX_RATIO / step + 1e-6) * step)
    }
}
