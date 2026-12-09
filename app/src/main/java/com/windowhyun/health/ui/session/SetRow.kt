package com.windowhyun.health.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.core.util.formatWeightValue
import com.windowhyun.health.domain.model.WorkoutSet
import com.windowhyun.health.ui.components.ConfirmDialog

// 세트 한 줄의 가로 구성. 열 머리글([SetColumnHeader])이 같은 값을 써서 칸과 머리글이 어긋나지 않는다.
private val RowPadding = 4.dp
private val RowSpacing = 8.dp
private val NumberTagWidth = 40.dp
private val CompleteButtonSize = 52.dp

// 삭제 버튼. 눈에 보이는 ✕ 는 작아도 누르는 영역은 48dp 를 지킨다.
private val RemoveButtonSize = 48.dp

// 중량 칸과 횟수 칸의 폭 비율. 중량은 "102.5" 처럼 다섯 글자까지 들어가야 해서 더 넓게 준다.
private const val WeightColumn = 3f
private const val RepsColumn = 2f

private val FieldHeight = 56.dp
private val FieldPadding = 8.dp

/**
 * 입력칸 숫자는 22sp 에서 시작해, 칸에 들어갈 때까지 한 단계씩 줄인다.
 * 320dp 폰에 글자 크기 130% 를 겹치면 중량 칸의 안쪽이 44dp 안팎이라 "102.5" 가 14sp 로도 넘친다.
 */
private val FieldFontSizes = listOf(22.sp, 20.sp, 18.sp, 16.sp, 14.sp, 12.sp)

/** 가장 작은 단계로도 넘칠 때 비율로 줄이는 한계. 이보다 작으면 숫자를 알아보기 어렵다. */
private val MinFieldFontSize = 8.sp

/**
 * 세트 한 줄. 중량/횟수 입력과 완료 버튼을 한 손으로 누를 수 있게 크게 배치한다.
 *
 * 입력값은 화면에서만 보관하다가 값이 바뀔 때마다 [onValuesChange] 로 저장한다.
 * DB 의 값으로 매번 되돌리지 않기 때문에 타이핑 중 커서가 튀지 않는다.
 *
 * 운동의 기록 방식에 따라 보이는 입력칸이 달라진다.
 * 플랭크처럼 시간으로 재는 운동은 중량·횟수 대신 시간만 받는다.
 *
 * 칸 안에는 숫자만 넣는다. 단위(kg · 회 · 분 · 초)는 목록 위의 [SetColumnHeader] 가 알려 준다.
 * 단위를 칸 안에 두면 360dp 폰에서 숫자 자리가 30dp 안팎으로 줄어 "102.5" 가 보이지 않았다.
 */
@Composable
fun SetRow(
    set: WorkoutSet,
    weightUnit: WeightUnit,
    onValuesChange: (weightKg: Double, reps: Int, durationSeconds: Int) -> Unit,
    onToggleCompleted: (weightKg: Double, reps: Int, durationSeconds: Int) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    trackingType: ExerciseTrackingType = ExerciseTrackingType.WEIGHT_REPS,
    onCycleSetType: (() -> Unit)? = null,
    /** 완료 버튼과 완료 색칠을 보일지. 끝난 기록을 고치는 화면에서는 끈다. */
    showComplete: Boolean = true,
) {
    // set.id 가 같은 동안에는 화면 입력값을 유지한다.
    // 0kg 을 글자 "0"으로 보여 주면 포커스를 받아도 전체 선택이 안 되어, 숫자를 치면
    // "0"에 이어붙어 "012.5" 처럼 보인다(횟수 칸은 이 문제가 없도록 빈 칸으로 시작한다).
    // 새 세트는 빈 칸으로 시작해 숫자를 바로 치게 하고, 저장된 중량이 있으면 그대로 보여 준다.
    var weightText by remember(set.id) {
        mutableStateOf(if (set.weightKg > 0) formatWeightValue(weightUnit.fromKg(set.weightKg)) else "")
    }
    var repsText by remember(set.id) { mutableStateOf(if (set.reps > 0) set.reps.toString() else "") }
    // 시간은 분과 초를 따로 받는다. 숫자 키패드에는 ':' 이 없어서 "1:30" 을 칠 수 없다.
    var minutesText by remember(set.id) {
        mutableStateOf(if (set.durationSeconds >= 60) (set.durationSeconds / 60).toString() else "")
    }
    var secondsText by remember(set.id) {
        mutableStateOf(if (set.durationSeconds > 0) (set.durationSeconds % 60).toString() else "")
    }

    fun weightKg() = weightKgOf(weightText, storedKg = set.weightKg, unit = weightUnit)
    fun reps() = repsText.toIntOrNull() ?: 0
    fun duration() = durationSecondsOf(minutesText, secondsText)

    // 끝낸 세트를 지우면 기록이 사라진다. 완료 버튼 바로 옆이라 잘못 누르기 쉬워 한 번 묻는다.
    var confirmRemove by remember(set.id) { mutableStateOf(false) }

    val isWarmup = set.setType == SetType.WARMUP
    // 끝낸 세트는 라임을 옅게 깐다. 한눈에 "어디까지 했는지"가 보이되 입력칸 글자는 그대로 읽힌다.
    val background = when {
        !showComplete -> Color.Transparent
        set.completed && isWarmup -> MaterialTheme.colorScheme.surfaceVariant
        set.completed -> MaterialTheme.healthColors.accent.copy(alpha = 0.28f)
        else -> Color.Transparent
    }
    // 완료 버튼을 누를 수 있는 조건은 기록 방식에 따라 다르다.
    val hasValue = when (trackingType) {
        ExerciseTrackingType.TIME -> duration() > 0
        else -> reps() > 0
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background, MaterialTheme.shapes.small)
            .padding(horizontal = RowPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RowSpacing),
    ) {
        SetNumberChip(set = set, onCycleSetType = onCycleSetType)

        when (trackingType) {
            ExerciseTrackingType.WEIGHT_REPS -> {
                NumberField(
                    value = weightText,
                    onValueChange = {
                        weightText = sanitizeWeightInput(it)
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    label = "${set.setNumber}세트 중량(${weightUnit.label})",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.weight(WeightColumn),
                )
                NumberField(
                    value = repsText,
                    onValueChange = {
                        repsText = it.filter { ch -> ch.isDigit() }
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    label = "${set.setNumber}세트 횟수",
                    modifier = Modifier.weight(RepsColumn),
                )
            }

            ExerciseTrackingType.REPS_ONLY -> NumberField(
                value = repsText,
                onValueChange = {
                    repsText = it.filter { ch -> ch.isDigit() }
                    onValuesChange(weightKg(), reps(), duration())
                },
                label = "${set.setNumber}세트 횟수",
                modifier = Modifier.weight(WeightColumn + RepsColumn),
            )

            ExerciseTrackingType.TIME -> {
                NumberField(
                    value = minutesText,
                    onValueChange = {
                        minutesText = it.filter { ch -> ch.isDigit() }.take(3)
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    label = "${set.setNumber}세트 시간(분)",
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    value = secondsText,
                    onValueChange = {
                        secondsText = it.filter { ch -> ch.isDigit() }.take(4)
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    label = "${set.setNumber}세트 시간(초)",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (showComplete) {
            CompleteButton(
                completed = set.completed,
                enabled = set.completed || hasValue,
                onClick = { onToggleCompleted(weightKg(), reps(), duration()) },
            )
        }

        IconButton(
            onClick = { if (set.completed) confirmRemove = true else onRemove() },
            modifier = Modifier.size(RemoveButtonSize),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "세트 삭제",
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }

    if (confirmRemove) {
        ConfirmDialog(
            title = "세트를 삭제할까요?",
            message = "${set.setNumber}번 세트의 기록이 사라지고 되돌릴 수 없습니다.",
            confirmLabel = "삭제",
            onConfirm = {
                confirmRemove = false
                onRemove()
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

/**
 * 세트 완료 버튼. 운동 중 가장 많이 누르는 버튼이라 크게(52dp) 두고,
 * 끝나면 라임 면에 검정 체크로 바뀐다(색 + 체크 표시 + 접근성 설명이 함께 바뀐다).
 */
@Composable
private fun CompleteButton(completed: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.healthColors
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = Modifier
            .size(CompleteButtonSize)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .background(if (completed) colors.accent else Color.Transparent)
            .then(if (completed) Modifier else Modifier.border(1.dp, ink, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = if (completed) "세트 완료 취소" else "세트 완료",
            tint = if (completed) colors.onAccent else ink,
            modifier = Modifier.size(28.dp),
        )
    }
}

/**
 * 세트 번호. 누르면 종류가 본세트 → 워밍업 → 드롭 → 실패 순으로 바뀐다.
 * 본세트는 숫자만, 그 밖의 종류는 상자로 감싸 구분한다(색에만 기대지 않는다).
 *
 * 종류를 고르는 별도 메뉴를 두지 않는 이유는, 운동 중 조작을 한 번으로 끝내기 위해서다.
 */
@Composable
private fun SetNumberChip(set: WorkoutSet, onCycleSetType: (() -> Unit)?) {
    val special = set.setType != SetType.NORMAL
    val label = set.setType.shortLabel.ifEmpty { "${set.setNumber}" }
    val ink = MaterialTheme.colorScheme.onSurface
    val tag = Modifier
        .size(30.dp)
        .then(if (special) Modifier.border(1.dp, ink, MaterialTheme.shapes.extraSmall) else Modifier)

    // W · D · F 한 글자만으로는 화면 읽기 도구가 무엇인지 알 수 없다. 번호와 종류, 누르면 바뀐다는 것을 말해 준다.
    val description = "${set.setNumber}번 세트, ${set.setType.label}" +
        if (onCycleSetType != null) ". 누르면 종류가 바뀝니다" else ""
    Box(
        modifier = Modifier
            .size(width = NumberTagWidth, height = 48.dp)
            .semantics { contentDescription = description }
            .then(
                if (onCycleSetType != null) Modifier.clickable(role = Role.Button, onClick = onCycleSetType) else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = tag, contentAlignment = Alignment.Center) {
            Text(text = label, style = MaterialTheme.typography.titleMedium, color = ink)
        }
    }
}

/**
 * 세트 목록 위에 한 번 놓는 열 머리글. 칸 안에 단위를 넣는 대신 여기서 "kg · 회" 로 알려 준다.
 *
 * 폭은 [SetRow] 와 같은 값(번호 칸 · 입력칸 비율 · 완료 · 삭제 버튼)으로 맞춰서 칸 바로 위에 놓인다.
 * 칸마다 화면 읽기 도구용 설명이 따로 있어서, 머리글은 읽기 순서에서 뺀다.
 */
@Composable
fun SetColumnHeader(
    trackingType: ExerciseTrackingType,
    weightUnit: WeightUnit,
    modifier: Modifier = Modifier,
    /** [SetRow] 의 `showComplete` 와 같은 값. 완료 버튼이 없으면 그 자리를 비우지 않는다. */
    showComplete: Boolean = true,
) {
    val columns = when (trackingType) {
        ExerciseTrackingType.WEIGHT_REPS -> listOf(weightUnit.label to WeightColumn, "회" to RepsColumn)
        ExerciseTrackingType.REPS_ONLY -> listOf("회" to WeightColumn + RepsColumn)
        ExerciseTrackingType.TIME -> listOf("분" to 1f, "초" to 1f)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = RowPadding)
            .clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RowSpacing),
    ) {
        Spacer(Modifier.width(NumberTagWidth))
        columns.forEach { (label, weight) ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(weight),
            )
        }
        if (showComplete) Spacer(Modifier.width(CompleteButtonSize))
        Spacer(Modifier.width(RemoveButtonSize))
    }
}

/**
 * 숫자 입력칸. 테두리와 숫자만 있고 단위는 없다(위의 [SetColumnHeader] 가 알려 준다).
 *
 * 기본 OutlinedTextField 는 좌우 안쪽 여백이 16dp 라서 좁은 칸에 다섯 글자("102.5")가 들어가지 않는다.
 * 그래서 테두리·여백을 직접 그리고, 숫자는 칸 폭에 들어갈 때까지 22sp 에서 한 단계씩 줄인다
 * (글자 크기를 키워 둔 폰이나 320dp 폰에서도 값이 잘리지 않게).
 */
@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Number,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val ink = MaterialTheme.colorScheme.onSurface
    // 입력한 값이 이 화면의 핵심이라 크고 굵은 숫자로, 폭을 맞춰 자리가 흔들리지 않게 한다.
    val baseStyle = MaterialTheme.typography.displaySmall.copy(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        textAlign = TextAlign.Center,
        color = ink,
    )
    val measurer = rememberTextMeasurer()
    val padding = FieldPadding

    BoxWithConstraints(
        modifier = modifier
            .height(FieldHeight)
            .border(
                width = if (focused) {
                    OutlinedTextFieldDefaults.FocusedBorderThickness
                } else {
                    OutlinedTextFieldDefaults.UnfocusedBorderThickness
                },
                // 쉬는 칸의 테두리는 3:1 이상 대비가 나는 outline 색을 쓴다(연한 구분선 색은 칸이 안 보인다).
                color = if (focused) ink else MaterialTheme.colorScheme.outline,
                shape = OutlinedTextFieldDefaults.shape,
            ),
    ) {
        val innerWidth = constraints.maxWidth - with(LocalDensity.current) { (padding * 2).roundToPx() }
        val style = remember(value, innerWidth, baseStyle, measurer) {
            fieldTextStyle(value, innerWidth, baseStyle, measurer)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            // 라벨 글자는 보이지 않게 두지만(칸이 좁다) 화면 읽기 도구에는 "3세트 중량(kg)"처럼 알려 준다.
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = label },
            singleLine = true,
            textStyle = style,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            interactionSource = interactionSource,
            cursorBrush = SolidColor(ink),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = padding),
                    contentAlignment = Alignment.Center,
                ) { innerTextField() }
            },
        )
    }
}

/**
 * [text] 가 [availableWidthPx] 안에 들어가는 가장 큰 글자 크기를 [FieldFontSizes] 에서 고른다.
 * 가장 작은 단계로도 안 들어가면 폭에 맞게 비율로 더 줄인다([MinFieldFontSize] 까지).
 */
internal fun fieldTextStyle(
    text: String,
    availableWidthPx: Int,
    base: TextStyle,
    measurer: TextMeasurer,
): TextStyle {
    if (text.isEmpty()) return base
    var width = 0
    for (size in FieldFontSizes) {
        val candidate = base.copy(fontSize = size)
        width = measurer.measure(text, candidate, softWrap = false, maxLines = 1).size.width
        if (width <= availableWidthPx) return candidate
    }
    // 글자 폭은 크기에 거의 비례한다. 2% 는 반올림으로 한 픽셀 넘치는 일이 없게 두는 여유.
    val smallest = FieldFontSizes.last().value
    val fitted = if (width > 0) smallest * availableWidthPx / width * 0.98f else smallest
    return base.copy(fontSize = fitted.coerceAtLeast(MinFieldFontSize.value).sp)
}

/**
 * 중량 입력칸의 글자를 kg 으로 바꾼다.
 *
 * 입력칸은 저장값을 소수 1자리로 반올림해 보여 준다. 그 글자를 그대로 kg 으로 되돌리면
 * 손대지 않은 중량이 바뀐다(61.25kg -> "61.3" -> 61.3kg, lb 로 볼 때 100kg -> "220.5" -> 100.017kg).
 * 완료만 눌러도 값이 올라가 가짜 최고 기록이 생기므로, 글자가 저장값을 표시한 것과 같으면
 * 저장값을 그대로 쓴다.
 */
internal fun weightKgOf(text: String, storedKg: Double, unit: WeightUnit): Double {
    if (text == formatWeightValue(unit.fromKg(storedKg))) return storedKg
    return text.toDoubleOrNull()?.let { unit.toKg(it) } ?: 0.0
}

/**
 * 중량 입력칸에 들어온 글자를 정리한다. 숫자와 소수점 하나만 남긴다.
 *
 * 소수점을 두 번 치면(`1.2.3`) 읽을 수 없는 값이라 저장할 때 조용히 0kg 이 된다. 처음 하나만 남겨서
 * 그런 일이 없게 한다. 키보드에 따라 소수점이 쉼표로 나오기도 해서 쉼표도 소수점으로 본다.
 */
internal fun sanitizeWeightInput(raw: String): String {
    val out = StringBuilder()
    var hasDot = false
    for (ch in raw) {
        when {
            ch.isDigit() -> out.append(ch)
            (ch == '.' || ch == ',') && !hasDot -> {
                out.append('.')
                hasDot = true
            }
        }
    }
    return out.toString()
}

/**
 * 분·초 입력을 초로 바꾼다. 초 칸에 90 처럼 60 이상을 넣어도 그대로 더한다
 * (1분 30초로 읽는 편이 되묻는 것보다 운동 중에 덜 번거롭다).
 */
internal fun durationSecondsOf(minutesText: String, secondsText: String): Int {
    val minutes = minutesText.toIntOrNull() ?: 0
    val seconds = secondsText.toIntOrNull() ?: 0
    return minutes * 60 + seconds
}
