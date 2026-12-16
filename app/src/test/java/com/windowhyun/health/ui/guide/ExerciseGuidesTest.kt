package com.windowhyun.health.ui.guide

import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.core.model.ExerciseCategory
import com.windowhyun.health.data.seed.DefaultExercises
import com.windowhyun.health.domain.model.Exercise
import org.junit.Test

class ExerciseGuidesTest {

    private fun exercise(name: String, part: BodyPart) =
        Exercise(id = 1, name = name, category = ExerciseCategory.BARBELL, bodyPart = part)

    @Test
    fun `exercises with an illustration use its muscles and are exact`() {
        val guide = ExerciseGuides.forExercise(exercise("벤치프레스", BodyPart.CHEST))!!
        assertThat(guide.exact).isTrue()
        assertThat(guide.illustration).isNotNull()
        assertThat(guide.primary).containsExactly(MuscleGroup.CHEST)
    }

    @Test
    fun `other exercises are guessed from the name and flagged as approximate`() {
        val curl = ExerciseGuides.forExercise(exercise("바벨 컬", BodyPart.ARM))!!
        assertThat(curl.primary).containsExactly(MuscleGroup.BICEPS)
        assertThat(curl.exact).isFalse()
        assertThat(curl.illustration).isNull()
    }

    @Test
    fun `unknown names fall back to the body part and cardio has no guide`() {
        val legs = ExerciseGuides.forExercise(exercise("이상한 이름", BodyPart.LEG))!!
        assertThat(legs.primary).contains(MuscleGroup.QUADRICEPS)
        assertThat(ExerciseGuides.forExercise(exercise("러닝머신", BodyPart.CARDIO))).isNull()
    }

    @Test
    fun `every built-in exercise except cardio and full body gets a guide`() {
        val missing = DefaultExercises.all
            .filter { it.bodyPart != BodyPart.CARDIO && it.bodyPart != BodyPart.FULL_BODY }
            .filter { ExerciseGuides.forExercise(Exercise(1, it.name, it.category, it.bodyPart)) == null }
        assertThat(missing).isEmpty()
    }

    @Test
    fun `illustration poses stay inside their viewport`() {
        ExerciseIllustrations.all.forEach { e ->
            listOf(e.start, e.end).forEach { pose ->
                listOf(pose.head, pose.shoulder, pose.elbow, pose.wrist, pose.hip, pose.knee, pose.ankle).forEach { p ->
                    assertThat(p.x).isAtLeast(e.viewport.left)
                    assertThat(p.x).isAtMost(e.viewport.right)
                    assertThat(p.y).isAtLeast(e.viewport.top)
                    assertThat(p.y).isAtMost(e.viewport.bottom)
                }
            }
        }
    }
}
