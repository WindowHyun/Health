package com.windowhyun.health.domain

import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.domain.model.Exercise
import com.windowhyun.health.domain.model.FiveThreeOne
import com.windowhyun.health.domain.model.FiveThreeOnePlan
import com.windowhyun.health.domain.model.WeightSuggestion.Kind
import com.windowhyun.health.domain.model.WorkoutSet
import com.windowhyun.health.domain.model.suggestNextWeight
import org.junit.Test

class NextWeightTest {

    private val bench = Exercise(1, "벤치프레스", ExerciseCategory.BARBELL, BodyPart.CHEST)
    private val squat = Exercise(2, "스쿼트", ExerciseCategory.BARBELL, BodyPart.LEG)
    private val raise = Exercise(3, "사이드 레터럴 레이즈", ExerciseCategory.DUMBBELL, BodyPart.SHOULDER)

    private fun sets(vararg values: Pair<Double, Int>, type: SetType = SetType.NORMAL, completed: Boolean = true) =
        values.mapIndexed { i, (kg, reps) -> WorkoutSet(i + 1L, i + 1, kg, reps, completed, setType = type) }

    @Test
    fun `all reps held raises the weight, more for lower body barbell lifts`() {
        val upper = suggestNextWeight(sets(80.0 to 8, 80.0 to 8, 80.0 to 8), bench, WeightUnit.KG)!!
        assertThat(upper.kind).isEqualTo(Kind.INCREASE)
        assertThat(upper.weightKg).isWithin(1e-6).of(82.5)
        assertThat(upper.reps).isEqualTo(8)

        assertThat(suggestNextWeight(sets(100.0 to 5, 100.0 to 5), squat, WeightUnit.KG)!!.weightKg)
            .isWithin(1e-6).of(105.0)
    }

    @Test
    fun `dropped reps repeat the same weight`() {
        val s = suggestNextWeight(sets(80.0 to 8, 80.0 to 8, 80.0 to 6), bench, WeightUnit.KG)!!
        assertThat(s.kind).isEqualTo(Kind.HOLD)
        assertThat(s.weightKg).isEqualTo(80.0)
        assertThat(s.reps).isEqualTo(8)
    }

    @Test
    fun `light weights add reps first and jump only at fifteen`() {
        val s = suggestNextWeight(sets(8.0 to 12, 8.0 to 12), raise, WeightUnit.KG)!!
        assertThat(s.kind).isEqualTo(Kind.ADD_REPS)
        assertThat(s.reps).isEqualTo(13)
        assertThat(suggestNextWeight(sets(8.0 to 15, 8.0 to 15), raise, WeightUnit.KG)!!.weightKg)
            .isWithin(1e-6).of(10.0)
    }

    @Test
    fun `no suggestion without enough evidence`() {
        assertThat(suggestNextWeight(emptyList(), bench, WeightUnit.KG)).isNull()
        // 점점 올리는 방식은 맨 위 무게가 한 세트뿐이다.
        assertThat(suggestNextWeight(sets(60.0 to 10, 70.0 to 8, 80.0 to 6), bench, WeightUnit.KG)).isNull()
        assertThat(suggestNextWeight(sets(40.0 to 10, 40.0 to 10, type = SetType.WARMUP), bench, WeightUnit.KG)).isNull()
        val plank = bench.copy(name = "플랭크", trackingType = ExerciseTrackingType.TIME)
        assertThat(suggestNextWeight(sets(80.0 to 8, 80.0 to 8), plank, WeightUnit.KG)).isNull()
        assertThat(suggestNextWeight(sets(30.0 to 8, 30.0 to 8), bench.copy(name = "어시스트 풀업"), WeightUnit.KG)).isNull()
    }

    @Test
    fun `pounds step in pounds`() {
        val lb = WeightUnit.LB
        val s = suggestNextWeight(sets(lb.toKg(135.0) to 8, lb.toKg(135.0) to 8), bench, lb)!!
        assertThat(lb.fromKg(s.weightKg)).isWithin(1e-6).of(140.0)
    }

    @Test
    fun `only untouched working sets at the old top weight are targets`() {
        val s = suggestNextWeight(sets(80.0 to 8, 80.0 to 8), bench, WeightUnit.KG)!!
        val now = listOf(
            WorkoutSet(1, 1, 60.0, 10, false),
            WorkoutSet(2, 2, 80.0, 8, true),
            WorkoutSet(3, 3, 80.0, 8, false),
            WorkoutSet(4, 4, 80.0, 8, false, setType = SetType.DROP),
            WorkoutSet(5, 5, 75.0, 8, false),
        )
        assertThat(s.targets(now).map { it.id }).containsExactly(3L)
        // 오늘 더 무겁게 했으면 가벼운 추천은 사라진다.
        assertThat(s.targets(now + WorkoutSet(6, 6, 90.0, 5, true))).isEmpty()
    }

    @Test
    fun `five three one percentages round to plates`() {
        fun kg(week: Int) = FiveThreeOne.sets(100.0, week, WeightUnit.KG).map { it.weightKg to it.repsLabel }
        assertThat(kg(1)).containsExactly(65.0 to "5", 75.0 to "5", 85.0 to "5+").inOrder()
        assertThat(kg(2)).containsExactly(70.0 to "3", 80.0 to "3", 90.0 to "3+").inOrder()
        assertThat(kg(3)).containsExactly(75.0 to "5", 85.0 to "3", 95.0 to "1+").inOrder()
        assertThat(kg(4)).containsExactly(40.0 to "5", 50.0 to "5", 60.0 to "5").inOrder()
        // 92.5 × 65% = 60.125, 75% = 69.375, 85% = 78.625
        assertThat(FiveThreeOne.sets(92.5, 1, WeightUnit.KG).map { it.weightKg })
            .containsExactly(60.0, 70.0, 77.5).inOrder()
    }

    @Test
    fun `training max starts at ninety percent rounded down`() {
        assertThat(FiveThreeOne.initialTrainingMaxKg(100.0, WeightUnit.KG)).isEqualTo(90.0)
        assertThat(FiveThreeOne.initialTrainingMaxKg(107.0, WeightUnit.KG)).isEqualTo(95.0)
    }

    @Test
    fun `weeks advance per workout and the cycle raises the training max`() {
        val used = FiveThreeOnePlan(100.0, week = 1, appliedWorkoutId = 7)
        assertThat(used.forWorkout(7, squat, WeightUnit.KG).week).isEqualTo(1)
        assertThat(used.forWorkout(8, squat, WeightUnit.KG)).isEqualTo(FiveThreeOnePlan(100.0, 2))
        val last = used.copy(week = 4)
        assertThat(last.forWorkout(8, squat, WeightUnit.KG)).isEqualTo(FiveThreeOnePlan(105.0, 1))
        assertThat(last.forWorkout(8, bench, WeightUnit.KG)).isEqualTo(FiveThreeOnePlan(102.5, 1))
    }
}
