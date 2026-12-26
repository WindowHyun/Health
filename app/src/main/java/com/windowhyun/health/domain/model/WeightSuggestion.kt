package com.windowhyun.health.domain.model

import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.core.model.WeightUnit
import kotlin.math.abs

/**
 * 지난 기록으로 정한 다음 무게.
 *
 * @param baseWeightKg 지난번 가장 무거웠던 본세트의 무게. 이 무게로 채워진 세트만 바꾼다(준비용 가벼운 세트는 그대로).
 */
data class WeightSuggestion(
    val kind: Kind,
    val baseWeightKg: Double,
    val weightKg: Double,
    val reps: Int,
) {
    enum class Kind {
        /** 지난번 횟수를 모두 채웠다 → 무게를 올린다. */
        INCREASE,

        /** 채웠지만 한 단계 올리기에는 무게가 너무 가볍다(올림 폭이 10% 초과) → 횟수를 먼저 늘린다. */
        ADD_REPS,

        /** 뒤 세트에서 횟수가 떨어졌다 → 같은 무게로 다시 채운다. */
        HOLD,
    }

    /** 이 추천을 넣을 세트. 끝낸 세트, 워밍업 · 드롭 · 실패 세트, 직접 무게를 고친 세트는 건드리지 않는다. */
    fun targets(sets: List<WorkoutSet>): List<WorkoutSet> {
        // 오늘 이미 추천보다 무겁게 했으면 더 가벼운 무게를 권하지 않는다.
        if (sets.any { it.completed && it.setType == SetType.NORMAL && it.weightKg > weightKg + 0.05 }) return emptyList()
        return sets.filter { set ->
            !set.completed && set.setType == SetType.NORMAL && sameWeight(set.weightKg, baseWeightKg) &&
                (kind == Kind.INCREASE || set.reps < reps)
        }
    }
}

private fun sameWeight(a: Double, b: Double) = abs(a - b) < 0.05

/** 한 단계 올리는 폭(사용자 단위). 하체 바벨과 데드리프트는 크게, 덤벨은 한 칸(2kg), 나머지는 2.5kg. */
private fun incrementOf(exercise: Exercise, unit: WeightUnit): Double {
    val bigLift = exercise.category == ExerciseCategory.BARBELL && isLowerBodyLift(exercise)
    return when (unit) {
        WeightUnit.KG -> if (bigLift) 5.0 else if (exercise.category == ExerciseCategory.DUMBBELL) 2.0 else 2.5
        WeightUnit.LB -> if (bigLift) 10.0 else 5.0
    }
}

internal fun isLowerBodyLift(exercise: Exercise): Boolean =
    exercise.bodyPart == BodyPart.LEG || exercise.name.contains("데드리프트")

private const val MAX_JUMP_RATIO = 0.10
private const val REPS_BEFORE_FORCED_JUMP = 15

/**
 * 지난 운동의 세트로 다음 무게를 추천한다. 판단할 근거가 모자라면 null.
 *
 * 가장 무거운 본세트가 두 개 이상일 때만 판단한다. 하나뿐이면(점점 올리는 방식) 횟수를 유지했는지 알 수 없다.
 */
fun suggestNextWeight(lastSets: List<WorkoutSet>, exercise: Exercise, unit: WeightUnit): WeightSuggestion? {
    if (exercise.trackingType != ExerciseTrackingType.WEIGHT_REPS) return null
    // 보조 머신은 무게를 올리면 오히려 쉬워진다.
    if (exercise.name.contains("어시스트")) return null

    val working = lastSets.filter { it.completed && it.setType == SetType.NORMAL && it.weightKg > 0 && it.reps > 0 }
    val top = working.maxOfOrNull { it.weightKg } ?: return null
    val topSets = working.filter { sameWeight(it.weightKg, top) }
    if (topSets.size < 2) return null

    val target = topSets.first().reps
    if (topSets.any { it.reps < target }) {
        return WeightSuggestion(WeightSuggestion.Kind.HOLD, top, top, target)
    }
    val shown = unit.fromKg(top)
    val step = incrementOf(exercise, unit)
    if (step > shown * MAX_JUMP_RATIO && target < REPS_BEFORE_FORCED_JUMP) {
        return WeightSuggestion(WeightSuggestion.Kind.ADD_REPS, top, top, target + 1)
    }
    return WeightSuggestion(WeightSuggestion.Kind.INCREASE, top, unit.toKg(shown + step), target)
}
