package com.windowhyun.health.ui.guide

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.windowhyun.health.core.designsystem.theme.healthColors
import androidx.compose.material3.MaterialTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 운동 자세 일러스트(옆모습). 관절 일곱 곳의 위치만 정해 두면 몸을 그린다.
 *
 * 시작 자세와 끝 자세의 관절 위치를 [phase] (0 = 시작, 1 = 끝) 로 이어 그린다. 쓰이는 근육은 주황으로 칠하고,
 * 힘을 쓰는 순간일수록 진하다.
 */
class Pose(
    val head: Offset,
    val shoulder: Offset,
    val elbow: Offset,
    val wrist: Offset,
    val hip: Offset,
    val knee: Offset,
    val ankle: Offset,
)

private fun lerp(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

private fun lerp(a: Pose, b: Pose, t: Float) = Pose(
    lerp(a.head, b.head, t), lerp(a.shoulder, b.shoulder, t), lerp(a.elbow, b.elbow, t), lerp(a.wrist, b.wrist, t),
    lerp(a.hip, b.hip, t), lerp(a.knee, b.knee, t), lerp(a.ankle, b.ankle, t),
)

/** 근육이 힘을 쓰는 시점. UP 은 끝 자세에 가까울수록, HOLD 는 내내 비슷하게 쓴다. */
enum class Effort { UP, HOLD }

enum class Prop { NONE, BENCH, PULL_UP_BAR }
enum class PlateAt { NONE, WRIST, SHOULDER }

/** 한 종목의 일러스트 정의. [activity] 는 근육 → (세기 0~1, 시점). */
class ExerciseIllustration(
    val name: String,
    val start: Pose,
    val end: Pose,
    /** 가슴이 향하는 방향(그림 좌표). */
    val face: Offset,
    val prop: Prop,
    val plate: PlateAt,
    val activity: Map<MuscleGroup, Pair<Float, Effort>>,
    val startLabel: String,
    val endLabel: String,
    val shoeDirection: Offset = Offset(1f, 0f),
    val bigPlate: Boolean = false,
    /** 그림에서 보여 줄 영역. 몸이 낮게 누운 자세는 위쪽 빈 곳을 잘라 몸을 크게 보여 준다. */
    val viewport: androidx.compose.ui.geometry.Rect = androidx.compose.ui.geometry.Rect(28f, 6f, 216f, 196f),
) {
    val primary: Set<MuscleGroup> get() = activity.filter { it.value.first >= 0.85f }.keys
    val secondary: Set<MuscleGroup> get() = activity.filter { it.value.first < 0.85f }.keys
}

private fun pose(
    head: Pair<Float, Float>, sh: Pair<Float, Float>, el: Pair<Float, Float>, wr: Pair<Float, Float>,
    hip: Pair<Float, Float>, kn: Pair<Float, Float>, an: Pair<Float, Float>,
) = Pose(
    Offset(head.first, head.second), Offset(sh.first, sh.second), Offset(el.first, el.second),
    Offset(wr.first, wr.second), Offset(hip.first, hip.second), Offset(kn.first, kn.second), Offset(an.first, an.second),
)

object ExerciseIllustrations {
    val benchPress = ExerciseIllustration(
        name = "벤치프레스",
        start = pose(48f to 136f, 74f to 140f, 100f to 126f, 76f to 120f, 142f to 142f, 176f to 136f, 178f to 188f),
        end = pose(48f to 136f, 74f to 140f, 76f to 108f, 76f to 76f, 142f to 142f, 176f to 136f, 178f to 188f),
        face = Offset(0f, -1f), prop = Prop.BENCH, plate = PlateAt.WRIST,
        viewport = androidx.compose.ui.geometry.Rect(28f, 54f, 218f, 196f),
        activity = mapOf(
            MuscleGroup.CHEST to (1f to Effort.UP),
            MuscleGroup.FRONT_DELTOIDS to (0.55f to Effort.UP),
            MuscleGroup.TRICEPS to (0.7f to Effort.UP),
        ),
        startLabel = "내리기", endLabel = "밀기",
    )
    val squat = ExerciseIllustration(
        name = "스쿼트",
        start = pose(120f to 38f, 120f to 56f, 108f to 70f, 124f to 54f, 118f to 108f, 122f to 150f, 120f to 188f),
        end = pose(108f to 76f, 100f to 92f, 86f to 102f, 104f to 88f, 80f to 140f, 142f to 138f, 122f to 188f),
        face = Offset(1f, 0f), prop = Prop.NONE, plate = PlateAt.SHOULDER,
        activity = mapOf(
            MuscleGroup.QUADRICEPS to (1f to Effort.UP),
            MuscleGroup.GLUTEAL to (0.9f to Effort.UP),
            MuscleGroup.HAMSTRING to (0.5f to Effort.UP),
            MuscleGroup.LOWER_BACK to (0.5f to Effort.HOLD),
            MuscleGroup.CALVES to (0.35f to Effort.HOLD),
        ),
        startLabel = "서기", endLabel = "앉기",
    )
    val pullUp = ExerciseIllustration(
        name = "풀업",
        start = pose(120f to 50f, 120f to 66f, 122f to 45f, 120f to 26f, 120f to 114f, 124f to 140f, 116f to 166f),
        end = pose(124f to 18f, 122f to 34f, 136f to 48f, 120f to 26f, 124f to 82f, 130f to 108f, 120f to 134f),
        face = Offset(1f, 0f), prop = Prop.PULL_UP_BAR, plate = PlateAt.NONE,
        activity = mapOf(
            MuscleGroup.UPPER_BACK to (1f to Effort.UP),
            MuscleGroup.BICEPS to (0.7f to Effort.UP),
            MuscleGroup.TRAPEZIUS to (0.5f to Effort.UP),
            MuscleGroup.FOREARM to (0.5f to Effort.HOLD),
        ),
        startLabel = "매달리기", endLabel = "당기기",
    )
    val deadlift = ExerciseIllustration(
        name = "데드리프트",
        start = pose(138f to 82f, 126f to 94f, 126f to 124f, 126f to 152f, 86f to 120f, 124f to 142f, 112f to 188f),
        end = pose(120f to 38f, 118f to 56f, 118f to 88f, 116f to 120f, 116f to 108f, 118f to 150f, 116f to 188f),
        face = Offset(1f, 0f), prop = Prop.NONE, plate = PlateAt.WRIST, bigPlate = true,
        activity = mapOf(
            MuscleGroup.HAMSTRING to (1f to Effort.UP),
            MuscleGroup.GLUTEAL to (1f to Effort.UP),
            MuscleGroup.LOWER_BACK to (0.9f to Effort.HOLD),
            MuscleGroup.TRAPEZIUS to (0.5f to Effort.HOLD),
            MuscleGroup.QUADRICEPS to (0.5f to Effort.UP),
        ),
        startLabel = "내리기", endLabel = "들기",
    )
    val plank = ExerciseIllustration(
        name = "플랭크",
        start = pose(48f to 122f, 70f to 130f, 72f to 174f, 104f to 178f, 146f to 146f, 180f to 160f, 214f to 178f),
        end = pose(48f to 120f, 70f to 128f, 72f to 174f, 104f to 178f, 146f to 140f, 180f to 156f, 214f to 178f),
        face = Offset(0f, 1f), prop = Prop.NONE, plate = PlateAt.NONE,
        viewport = androidx.compose.ui.geometry.Rect(28f, 98f, 224f, 196f),
        activity = mapOf(
            MuscleGroup.ABS to (1f to Effort.HOLD),
            MuscleGroup.OBLIQUES to (0.6f to Effort.HOLD),
            MuscleGroup.FRONT_DELTOIDS to (0.5f to Effort.HOLD),
            MuscleGroup.GLUTEAL to (0.5f to Effort.HOLD),
        ),
        startLabel = "버티기", endLabel = "버티기",
    )

    val all = listOf(benchPress, squat, pullUp, deadlift, plank)

    fun byName(name: String): ExerciseIllustration? = all.firstOrNull { it.name == name }
}

// ---------- 그리기 ----------

private object Ink {
    val skin = Color(0xFFDFAE93)
    val skinShade = Color(0xFFC9957C)
    val top = Color(0xFFD5D9E0)
    val shorts = Color(0xFF2B2F38)
    val hair = Color(0xFF2A211A)
    val shoe = Color(0xFFF1F2F4)
    val sole = Color(0xFF8B9099)
    val plate = Color(0xFF16181C)
    val plateEdge = Color(0xFFA0A6B0)
    val plateCore = Color(0xFF262A31)
    val bench = Color(0xFF3A3F49)
    val benchLeg = Color(0xFF2C3037)
}

private operator fun Offset.plus(o: Offset) = Offset(x + o.x, y + o.y)
private operator fun Offset.minus(o: Offset) = Offset(x - o.x, y - o.y)
private operator fun Offset.times(k: Float) = Offset(x * k, y * k)
private fun Offset.norm(): Offset {
    val l = hypot(x, y).takeIf { it > 1e-4f } ?: 1f
    return Offset(x / l, y / l)
}
private fun Offset.dot(o: Offset) = x * o.x + y * o.y
private fun Offset.len() = hypot(x, y)

/** 둥근 끝을 가진 굵기가 변하는 막대(팔다리 한 마디). */
private fun limbPath(p: Offset, q: Offset, r1: Float, r2: Float): Path {
    val d = (q - p).norm()
    val n = Offset(-d.y, d.x)
    return Path().apply {
        moveTo((p + n * r1).x, (p + n * r1).y)
        lineTo((q + n * r2).x, (q + n * r2).y)
        lineTo((q - n * r2).x, (q - n * r2).y)
        lineTo((p - n * r1).x, (p - n * r1).y)
        close()
        addOval(androidx.compose.ui.geometry.Rect(p, r1))
        addOval(androidx.compose.ui.geometry.Rect(q, r2))
    }
}

/**
 * 둥근 끝을 가진 굵기가 변하는 막대. 막대와 두 끝 원을 한 모양으로 한 번에 칠한다.
 * 따로 칠하면 반투명일 때 겹친 곳만 진해져 얼룩처럼 보였다.
 */
private fun DrawScope.limb(p: Offset, q: Offset, r1: Float, r2: Float, color: Color, alpha: Float = 1f) {
    drawPath(limbPath(p, q, r1, r2), color, alpha)
}

private fun profile(k: FloatArray, t: Float): Float {
    val knots = floatArrayOf(0f, 0.3f, 0.68f, 1f)
    for (i in 0 until 3) {
        if (t <= knots[i + 1]) {
            val u = (t - knots[i]) / (knots[i + 1] - knots[i])
            val w = u * u * (3 - 2 * u)
            return k[i] + (k[i + 1] - k[i]) * w
        }
    }
    return k[3]
}

private fun DrawScope.torso(hip: Offset, shoulder: Offset, face: Offset, color: Color) {
    val axis = (shoulder - hip).norm()
    var n = Offset(-axis.y, axis.x)
    if (n.dot(face) < 0) n = n * -1f
    val length = (shoulder - hip).len()
    val front = floatArrayOf(9f, 8f, 12.5f, 9.5f)
    val back = floatArrayOf(10.5f, 7.5f, 11.5f, 8.5f)
    val steps = 16
    val f = ArrayList<Offset>()
    val b = ArrayList<Offset>()
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val c = hip + axis * (length * t)
        f += c + n * profile(front, t)
        b += c - n * profile(back, t)
    }
    val path = Path().apply {
        moveTo(f[0].x, f[0].y)
        f.drop(1).forEach { lineTo(it.x, it.y) }
        b.reversed().forEach { lineTo(it.x, it.y) }
        close()
    }
    drawPath(path, color)
    drawPath(path, color, style = Stroke(width = 1.5f))
}

private class Painter(
    val scope: DrawScope,
    val j: Pose,
    val illustration: ExerciseIllustration,
    val phase: Float,
    val accent: Color,
) {
    val face = illustration.face

    fun level(group: MuscleGroup): Float {
        val (strength, effort) = illustration.activity[group] ?: return 0f
        val v = when (effort) {
            Effort.UP -> phase
            Effort.HOLD -> 0.8f + 0.2f * sin(phase * PI.toFloat())
        }
        return v.coerceIn(0f, 1f) * strength
    }

    /** 힘을 거의 안 쓰는 순간에는 칠하지 않는다(옅은 주황이 얼룩처럼 보였다). */
    fun visible(group: MuscleGroup) = level(group) >= 0.3f
    fun alpha(group: MuscleGroup) = (0.25f + 0.7f * level(group)).coerceAtMost(0.92f)
    fun glow(group: MuscleGroup): Boolean {
        val strength = illustration.activity[group]?.first ?: return false
        return strength >= 0.85f && level(group) > 0.6f
    }

    /** 몸의 한 부분 위에 근육 모양을 덧칠한다. [side] 가 +1 이면 가슴 쪽, -1 이면 등 쪽. */
    fun muscle(
        group: MuscleGroup, p: Offset, q: Offset, from: Float, to: Float,
        off: Float, r: Float, side: Float, reference: Offset? = null,
    ) {
        if (!visible(group)) return
        val a = lerp(p, q, from)
        val b = lerp(p, q, to)
        val d = (q - p).norm()
        var n = Offset(-d.y, d.x)
        val ref = reference ?: face
        var s = n.dot(ref)
        if (abs(s) < 0.05f) s = n.dot(face).let { if (it == 0f) 1f else it }
        n = n * (if (s >= 0) side else -side)
        val a2 = a + n * off
        val b2 = b + n * off
        with(scope) {
            if (glow(group)) limb(a2, b2, r * 1.25f, r * 1.25f, accent, alpha(group) * 0.35f)
            limb(a2, b2, r * 0.92f, r, accent, alpha(group))
        }
    }

    fun disc(group: MuscleGroup, c: Offset, r: Float) {
        if (!visible(group)) return
        with(scope) {
            if (glow(group)) drawCircle(accent, r * 1.25f, c, alpha(group) * 0.35f)
            drawCircle(accent, r, c, alpha(group))
        }
    }
}

@Composable
fun PoseIllustration(
    illustration: ExerciseIllustration,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.healthColors.accent
    val label = if (phase < 0.5f) illustration.startLabel else illustration.endLabel
    Canvas(
        modifier = modifier
            .aspectRatio(illustration.viewport.width / illustration.viewport.height)
            .semantics { contentDescription = "${illustration.name} $label 자세 그림" },
    ) {
        val view = illustration.viewport
        val k = size.width / view.width
        scale(k, k, pivot = Offset.Zero) {
            translate(-view.left, -view.top) {
                drawIllustration(illustration, phase.coerceIn(0f, 1f), accent)
            }
        }
    }
}

private fun DrawScope.drawIllustration(e: ExerciseIllustration, phase: Float, accent: Color) {
    val j = lerp(e.start, e.end, phase)
    val face = e.face
    val p = Painter(this, j, e, phase, accent)

    // 바닥 그림자와 소품
    drawOval(Color.Black.copy(alpha = 0.35f), Offset(24f, 187f), androidx.compose.ui.geometry.Size(192f, 8f))
    if (e.prop == Prop.BENCH) {
        drawRoundRect(Ink.bench, Offset(36f, 150f), androidx.compose.ui.geometry.Size(122f, 13f), androidx.compose.ui.geometry.CornerRadius(6f))
        drawRoundRect(Ink.benchLeg, Offset(62f, 162f), androidx.compose.ui.geometry.Size(7f, 28f), androidx.compose.ui.geometry.CornerRadius(2f))
        drawRoundRect(Ink.benchLeg, Offset(128f, 162f), androidx.compose.ui.geometry.Size(7f, 28f), androidx.compose.ui.geometry.CornerRadius(2f))
    }

    // 다리 · 신발
    limb(j.hip, j.knee, 11.5f, 8.5f, Ink.skin)
    limb(j.knee, j.ankle, 7.6f, 5.2f, Ink.skinShade)
    limb(j.hip, lerp(j.hip, j.knee, 0.55f), 13f, 11f, Ink.shorts)
    val toe = j.ankle + e.shoeDirection.norm() * 11f
    limb(j.ankle + Offset(0f, 2.5f), toe + Offset(0f, 2.5f), 5f, 4.2f, Ink.sole)
    limb(j.ankle, toe, 5.2f, 4.4f, Ink.shoe)

    // 몸통 · 목 · 머리
    torso(j.hip, j.shoulder, face, Ink.top)
    limb(j.shoulder, j.head, 4.6f, 4.4f, Ink.skinShade)
    val hv = (j.head - j.shoulder).norm()
    val angle = (atan2(hv.y, hv.x) * 180f / PI.toFloat()) - 90f
    val hc = j.head
    drawCircle(Ink.hair, 9.6f, hc - face * 2.4f)
    val faceCenter = hc + face * 1.4f
    rotate(angle, faceCenter) {
        drawOval(Ink.skin, Offset(faceCenter.x - 7.6f, faceCenter.y - 9.2f), androidx.compose.ui.geometry.Size(15.2f, 18.4f))
    }
    drawCircle(Ink.skin, 1.9f, hc + face * 9.2f)

    // 팔
    limb(j.shoulder, j.elbow, 6.2f, 4.9f, Ink.skin)
    limb(j.shoulder, lerp(j.shoulder, j.elbow, 0.28f), 7.4f, 6.6f, Ink.top)
    limb(j.elbow, j.wrist, 4.7f, 3.5f, Ink.skinShade)
    drawCircle(Ink.skin, 4.3f, j.wrist)

    // 근육(주황)
    val arm = j.wrist - j.shoulder
    if (MuscleGroup.CHEST in e.activity) p.muscle(MuscleGroup.CHEST, j.hip, j.shoulder, 0.6f, 0.98f, 5f, 9.5f, 1f)
    if (MuscleGroup.FRONT_DELTOIDS in e.activity) p.disc(MuscleGroup.FRONT_DELTOIDS, j.shoulder, 9f)
    if (MuscleGroup.TRICEPS in e.activity) p.muscle(MuscleGroup.TRICEPS, j.shoulder, j.elbow, 0.12f, 0.88f, 1.2f, 5.6f, -1f, arm)
    if (MuscleGroup.BICEPS in e.activity) p.muscle(MuscleGroup.BICEPS, j.shoulder, j.elbow, 0.12f, 0.88f, 1.2f, 5.6f, 1f, arm)
    if (MuscleGroup.FOREARM in e.activity) p.muscle(MuscleGroup.FOREARM, j.elbow, j.wrist, 0.1f, 0.8f, 0f, 4.4f, 1f)
    if (MuscleGroup.QUADRICEPS in e.activity) p.muscle(MuscleGroup.QUADRICEPS, j.hip, j.knee, 0.08f, 0.92f, 3.5f, 8.6f, 1f)
    if (MuscleGroup.HAMSTRING in e.activity) p.muscle(MuscleGroup.HAMSTRING, j.hip, j.knee, 0.1f, 0.9f, 3.5f, 8f, -1f)
    if (MuscleGroup.CALVES in e.activity) p.muscle(MuscleGroup.CALVES, j.knee, j.ankle, 0.05f, 0.68f, 2.8f, 5.8f, -1f)
    if (MuscleGroup.GLUTEAL in e.activity) {
        val d = (j.shoulder - j.hip).norm()
        val n = Offset(-d.y, d.x)
        val sg = if (n.dot(face) >= 0) 1f else -1f
        p.disc(MuscleGroup.GLUTEAL, j.hip + n * (-sg * 7f), 10.5f)
    }
    if (MuscleGroup.LOWER_BACK in e.activity) p.muscle(MuscleGroup.LOWER_BACK, j.hip, j.shoulder, 0.05f, 0.6f, 5.5f, 6.2f, -1f)
    if (MuscleGroup.ABS in e.activity) p.muscle(MuscleGroup.ABS, j.hip, j.shoulder, 0.1f, 0.6f, 5.5f, 6.2f, 1f)
    if (MuscleGroup.TRAPEZIUS in e.activity) p.muscle(MuscleGroup.TRAPEZIUS, j.shoulder, j.head, 0f, 0.9f, 5f, 4.6f, -1f)
    if (MuscleGroup.UPPER_BACK in e.activity) p.muscle(MuscleGroup.UPPER_BACK, j.hip, j.shoulder, 0.3f, 0.95f, 5f, 9.6f, -1f)
    if (MuscleGroup.OBLIQUES in e.activity && MuscleGroup.ABS !in e.activity) {
        p.muscle(MuscleGroup.OBLIQUES, j.hip, j.shoulder, 0.1f, 0.55f, 5f, 5f, 1f)
    }

    // 바벨 원판 · 철봉
    val plateAt = when (e.plate) {
        PlateAt.WRIST -> j.wrist
        PlateAt.SHOULDER -> j.shoulder + Offset(0f, -2f)
        PlateAt.NONE -> null
    }
    if (plateAt != null) {
        val r = if (e.bigPlate) 18f else 12.5f
        drawCircle(Ink.plate, r, plateAt)
        drawCircle(Ink.plateEdge, r, plateAt, style = Stroke(width = 2.4f))
        drawCircle(Ink.plateCore, r * 0.55f, plateAt)
        drawCircle(Ink.plateEdge, 2.6f, plateAt)
    }
    if (e.prop == Prop.PULL_UP_BAR) {
        drawCircle(Color(0xFFB9BEC7), 3.6f, j.wrist + Offset(0f, -1f))
        drawRoundRect(Ink.bench, Offset(j.wrist.x + 4f, j.wrist.y - 3f), androidx.compose.ui.geometry.Size(40f, 4f), androidx.compose.ui.geometry.CornerRadius(2f))
    }
}
