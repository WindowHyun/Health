package com.windowhyun.health.ui.guide

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.domain.model.Exercise

/**
 * 운동 화면의 종목 아래에 놓는 "자세 · 근육" 칸.
 *
 * 접으면 한 줄(쓰는 근육 이름)만 남는다. 운동 중에는 세트 입력만 보고 싶을 때가 많아서,
 * 접은 상태를 설정에 기억해 다음 종목 · 다음 운동에도 이어 간다. 안내할 것이 없는 종목(유산소 등)에는 그리지 않는다.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ExerciseGuidePanel(
    exercise: Exercise,
    expanded: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val guide = remember(exercise.id, exercise.name, exercise.bodyPart) { ExerciseGuides.forExercise(exercise) } ?: return
    val illustration = guide.illustration
    var showMuscles by rememberSaveable(exercise.id) { mutableStateOf(illustration == null) }
    val primaryNames = guide.primary.joinToString(" · ") { it.label }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        // 머리 줄: 누르면 접고 편다.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { onToggle(!expanded) }
                .semantics {
                    contentDescription = "자세와 근육 안내"
                    stateDescription = if (expanded) "펼쳐짐" else "접힘"
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("자세 · 근육", style = MaterialTheme.typography.labelLarge)
            Text(
                text = if (guide.exact) "주동근 $primaryNames" else "주동근 $primaryNames (대략)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                if (illustration != null) {
                    ViewSwitch(showMuscles = showMuscles, onChange = { showMuscles = it })
                    Box(modifier = Modifier.height(4.dp))
                }
                if (illustration != null && !showMuscles) {
                    PoseStage(illustration)
                } else {
                    MuscleStage(guide)
                }
                Box(modifier = Modifier.height(12.dp))
                Tags(guide)
            }
        }
    }
}

@Composable
private fun ViewSwitch(showMuscles: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(false to "자세", true to "근육").forEach { (muscles, label) ->
            val selected = showMuscles == muscles
            // 보이는 칩은 작게 두되 누르는 영역은 48dp 이상으로(운동 중 손이 젖어 있어도 누르기 쉽게).
            Box(
                modifier = Modifier
                    .clickable(role = Role.Tab) { onChange(muscles) }
                    .semantics { this.selected = selected }
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(
                            if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** 시작 ↔ 끝 자세를 천천히 오가며 보여 준다. 양 끝에서는 잠깐 멈춘다. */
@Composable
private fun PoseStage(illustration: ExerciseIllustration) {
    val reduceMotion = rememberReduceMotion()
    val transition = rememberInfiniteTransition(label = "pose")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Reverse),
        label = "pose-phase",
    )
    // 0.18 이하는 시작에, 0.82 이상은 끝에 머문다. 그 사이는 부드럽게 이어 간다.
    val u = ((t - 0.18f) / 0.64f).coerceIn(0f, 1f)
    // 기기에서 애니메이션을 꺼 두었으면 움직이지 않고 끝 자세(힘을 쓰는 순간)만 보여 준다.
    val phase = if (reduceMotion) 1f else u * u * (3f - 2f * u)
    val step = if (phase < 0.5f) illustration.startLabel else illustration.endLabel

    Column {
        Box(modifier = Modifier.fillMaxWidth().height(STAGE_HEIGHT), contentAlignment = Alignment.Center) {
            PoseIllustration(illustration, phase, Modifier.fillMaxHeight())
        }
        // 단계 이름은 그림 밖 아래에 둔다(그림 위에 얹으면 바닥 · 벤치와 겹쳤다).
        Text(
            text = step,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.healthColors.accent,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun MuscleStage(guide: ExerciseGuide) {
    val reduceMotion = rememberReduceMotion()
    // 그림 데이터가 칸보다 살짝 아래로 내려가므로 아래 여백을 둬 이름표와 닿지 않게 한다.
    Row(
        modifier = Modifier.fillMaxWidth().height(STAGE_HEIGHT).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        MuscleFigure(BodyFace.FRONT, guide.primary, guide.secondary, Modifier.fillMaxHeight(), pulse = !reduceMotion)
        MuscleFigure(BodyFace.BACK, guide.primary, guide.secondary, Modifier.fillMaxHeight(), pulse = !reduceMotion)
    }
}

/** 색에만 기대지 않도록 주동근 · 보조근 이름을 글자로도 보여 준다. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Tags(guide: ExerciseGuide) {
    val accent = MaterialTheme.healthColors.accent
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        guide.primary.forEach {
            Text(
                text = "주동근 ${it.label}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(accent.copy(alpha = 0.15f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        guide.secondary.forEach {
            Text(
                text = "보조 ${it.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** 그림 칸 높이. 펼쳐도 세트 입력이 너무 아래로 밀리지 않게 낮게 둔다. */
private val STAGE_HEIGHT = 150.dp

/** 기기 설정에서 애니메이션을 껐는지(개발자 옵션 · 접근성의 "애니메이션 삭제"). */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
