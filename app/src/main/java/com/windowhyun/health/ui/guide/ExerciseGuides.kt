package com.windowhyun.health.ui.guide

import com.windowhyun.health.core.model.BodyPart
import com.windowhyun.health.domain.model.Exercise

/** 한 종목에서 쓰이는 근육. [illustration] 이 있으면 자세 그림도 보여 줄 수 있다. */
class ExerciseGuide(
    val primary: Set<MuscleGroup>,
    val secondary: Set<MuscleGroup>,
    val illustration: ExerciseIllustration? = null,
    /** 이름으로 정확히 맞춘 것인지(false 면 부위 · 이름 짐작이라 "대략"이라고 알린다). */
    val exact: Boolean = true,
)

/**
 * 종목 → 안내(근육 · 자세 그림). 자세 그림이 있는 종목은 그 그림의 근육을 쓰고,
 * 나머지는 이름의 낱말과 부위로 짐작한다. 짐작한 것은 [ExerciseGuide.exact] 가 false 다.
 */
object ExerciseGuides {

    private class Rule(val words: List<String>, val primary: Set<MuscleGroup>, val secondary: Set<MuscleGroup>)

    // 앞에 있는 규칙이 먼저 맞는다. 좁은 것(트라이셉스 · 컬)을 넓은 것(프레스)보다 앞에 둔다.
    private val rules = listOf(
        Rule(listOf("트라이셉", "푸시다운", "킥백", "딥스", "스컬"), setOf(MuscleGroup.TRICEPS), setOf(MuscleGroup.FRONT_DELTOIDS)),
        Rule(listOf("컬"), setOf(MuscleGroup.BICEPS), setOf(MuscleGroup.FOREARM)),
        Rule(listOf("레이즈", "페이스풀", "숄더"), setOf(MuscleGroup.FRONT_DELTOIDS, MuscleGroup.BACK_DELTOIDS), setOf(MuscleGroup.TRAPEZIUS)),
        Rule(listOf("슈러그"), setOf(MuscleGroup.TRAPEZIUS), setOf(MuscleGroup.FOREARM)),
        Rule(listOf("랫", "풀다운", "로우", "풀오버", "턱걸이", "친업"), setOf(MuscleGroup.UPPER_BACK), setOf(MuscleGroup.BICEPS, MuscleGroup.TRAPEZIUS, MuscleGroup.BACK_DELTOIDS)),
        Rule(listOf("백익스텐션", "굿모닝", "하이퍼"), setOf(MuscleGroup.LOWER_BACK), setOf(MuscleGroup.GLUTEAL, MuscleGroup.HAMSTRING)),
        Rule(listOf("힙쓰러스트", "브릿지", "글루트", "킥백"), setOf(MuscleGroup.GLUTEAL), setOf(MuscleGroup.HAMSTRING)),
        Rule(listOf("레그컬", "레그 컬", "루마니안"), setOf(MuscleGroup.HAMSTRING), setOf(MuscleGroup.GLUTEAL, MuscleGroup.LOWER_BACK)),
        Rule(listOf("카프", "종아리"), setOf(MuscleGroup.CALVES), setOf(MuscleGroup.SOLEUS)),
        Rule(listOf("런지", "레그프레스", "레그 프레스", "레그익스텐션", "레그 익스텐션", "핵", "스플릿"), setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEAL), setOf(MuscleGroup.HAMSTRING, MuscleGroup.CALVES)),
        Rule(listOf("크런치", "싯업", "레그레이즈", "레그 레이즈", "슬라이드", "롤아웃"), setOf(MuscleGroup.ABS), setOf(MuscleGroup.OBLIQUES)),
        Rule(listOf("트위스트", "사이드"), setOf(MuscleGroup.OBLIQUES), setOf(MuscleGroup.ABS)),
        Rule(listOf("푸시업", "펙덱", "플라이", "체스트", "벤치"), setOf(MuscleGroup.CHEST), setOf(MuscleGroup.FRONT_DELTOIDS, MuscleGroup.TRICEPS)),
        Rule(listOf("프레스"), setOf(MuscleGroup.FRONT_DELTOIDS), setOf(MuscleGroup.TRICEPS, MuscleGroup.TRAPEZIUS)),
    )

    private fun byBodyPart(part: BodyPart): Pair<Set<MuscleGroup>, Set<MuscleGroup>>? = when (part) {
        BodyPart.CHEST -> setOf(MuscleGroup.CHEST) to setOf(MuscleGroup.FRONT_DELTOIDS, MuscleGroup.TRICEPS)
        BodyPart.BACK -> setOf(MuscleGroup.UPPER_BACK) to setOf(MuscleGroup.BICEPS, MuscleGroup.TRAPEZIUS)
        BodyPart.SHOULDER -> setOf(MuscleGroup.FRONT_DELTOIDS) to setOf(MuscleGroup.TRICEPS, MuscleGroup.TRAPEZIUS)
        BodyPart.ARM -> setOf(MuscleGroup.BICEPS, MuscleGroup.TRICEPS) to setOf(MuscleGroup.FOREARM)
        BodyPart.LEG -> setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTEAL) to setOf(MuscleGroup.HAMSTRING, MuscleGroup.CALVES)
        BodyPart.CORE -> setOf(MuscleGroup.ABS) to setOf(MuscleGroup.OBLIQUES)
        BodyPart.FULL_BODY, BodyPart.CARDIO -> null
    }

    /** 안내할 것이 없으면(유산소 · 전신 등) null. 그때는 칸을 보여 주지 않는다. */
    fun forExercise(exercise: Exercise): ExerciseGuide? {
        ExerciseIllustrations.byName(exercise.name)?.let {
            return ExerciseGuide(it.primary, it.secondary, it)
        }
        val name = exercise.name.replace(" ", "")
        rules.firstOrNull { rule -> rule.words.any { name.contains(it.replace(" ", "")) } }?.let {
            return ExerciseGuide(it.primary, it.secondary, exact = false)
        }
        return byBodyPart(exercise.bodyPart)?.let { (p, s) -> ExerciseGuide(p, s, exact = false) }
    }
}
