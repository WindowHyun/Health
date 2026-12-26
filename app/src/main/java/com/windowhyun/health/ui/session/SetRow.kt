package com.windowhyun.health.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.core.util.formatWeightValue
import com.windowhyun.health.domain.model.WorkoutSet
import com.windowhyun.health.ui.components.ConfirmDialog
import com.windowhyun.health.ui.components.fitStyle

/**
 * 세트 한 줄. 중량/횟수 입력과 완료 버튼을 한 손으로 누를 수 있게 크게 배치한다.
 *
 * 입력값은 화면에서만 보관하다가 값이 바뀔 때마다 [onValuesChange] 로 저장한다.
 * DB 의 값으로 매번 되돌리지 않기 때문에 타이핑 중 커서가 튀지 않는다.
 *
 * 운동의 기록 방식에 따라 보이는 입력칸이 달라진다.
 * 플랭크처럼 시간으로 재는 운동은 중량·횟수 대신 시간만 받는다.
 *
 * 세트 번호를 누르면 메뉴가 열려 종류를 바꾸거나(본세트 · 워밍업 · 드롭 · 실패) 세트를 지운다.
 * 지우기는 완료 버튼 바로 옆에 두면 운동 중에 잘못 누르기 쉬워서 번호 메뉴 안으로 옮겼다.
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
    /** 종류를 바꾸는 메뉴 항목을 보일지. null 이면 메뉴에는 "세트 삭제"만 남는다. */
    onSetTypeChange: ((SetType) -> Unit)? = null,
    /** 완료 버튼과 완료 색칠을 보일지. 끝난 기록을 고치는 화면에서는 끈다. */
    showComplete: Boolean = true,
    /** 지난번 같은 순서의 세트. 아직 비어 있는 칸에 옅은 글씨로 보여 준다. */
    previousSet: WorkoutSet? = null,
    /** 앱이 이 세트에 넣은 값(무게 추천 · 5/3/1). 새 값이 오면 입력칸을 그 값으로 바꾼다. */
    applied: AppliedSetValues? = null,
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

    // 줄이 다시 만들어질 때는 위에서 저장된 값을 읽으므로, 그 뒤에 온 새 값만 반영한다.
    var seenVersion by remember(set.id) { mutableIntStateOf(applied?.version ?: 0) }
    LaunchedEffect(set.id, applied?.version) {
        if (applied != null && applied.version > seenVersion) {
            weightText = formatWeightValue(weightUnit.fromKg(applied.weightKg))
            repsText = applied.reps.toString()
            seenVersion = applied.version
        }
    }

    fun weightKg() = weightKgOf(weightText, storedKg = set.weightKg, unit = weightUnit)
    fun reps() = repsText.toIntOrNull() ?: 0
    fun duration() = durationSecondsOf(minutesText, secondsText)

    // 끝낸 세트를 지우면 기록이 사라진다. 메뉴에서 잘못 고르기 쉬워 한 번 묻는다.
    var confirmRemove by remember(set.id) { mutableStateOf(false) }

    val isWarmup = set.setType == SetType.WARMUP
    // 끝낸 세트는 주황을 옅게 깐다. 한눈에 "어디까지 했는지"가 보이되 입력칸 글자는 그대로 읽힌다.
    val background = when {
        !showComplete -> Color.Transparent
        set.completed && isWarmup -> MaterialTheme.colorScheme.surfaceVariant
        set.completed -> MaterialTheme.healthColors.accent.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    // 색을 깐 줄에서는 테두리가 묻히지 않게 한 단계 진한 색을 쓴다.
    val tinted = showComplete && set.completed

    // 완료 버튼을 누를 수 있는 조건은 기록 방식에 따라 다르다.
    val hasValue = when (trackingType) {
        ExerciseTrackingType.TIME -> duration() > 0
        else -> reps() > 0
    }
    // 값이 비어 있는 채로 완료를 누르면 그 칸으로 보내 준다(눌러도 아무 일이 없는 버튼을 만들지 않는다).
    val repsFocus = remember { FocusRequester() }
    val minutesFocus = remember { FocusRequester() }

    val previousWeight = previousSet?.weightKg?.takeIf { it > 0 }
        ?.let { formatWeightValue(weightUnit.fromKg(it)) }.orEmpty()
    val previousReps = previousSet?.reps?.takeIf { it > 0 }?.toString().orEmpty()
    val previousMinutes = previousSet?.durationSeconds?.takeIf { it >= 60 }?.let { (it / 60).toString() }.orEmpty()
    val previousSeconds = previousSet?.durationSeconds?.takeIf { it > 0 }?.let { (it % 60).toString() }.orEmpty()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background, MaterialTheme.shapes.medium)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SetNumberChip(
            set = set,
            highlighted = showComplete && set.completed,
            onSetTypeChange = onSetTypeChange,
            onRemove = { if (set.completed) confirmRemove = true else onRemove() },
        )

        when (trackingType) {
            ExerciseTrackingType.WEIGHT_REPS -> {
                NumberField(
                    value = weightText,
                    onValueChange = {
                        weightText = sanitizeWeightInput(it)
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    suffix = weightUnit.label,
                    label = "${set.setNumber}세트 중량",
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                    hint = previousWeight,
                    strongBorder = tinted,
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    value = repsText,
                    onValueChange = {
                        repsText = it.filter { ch -> ch.isDigit() }
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    suffix = "회",
                    label = "${set.setNumber}세트 횟수",
                    imeAction = ImeAction.Done,
                    hint = previousReps,
                    strongBorder = tinted,
                    focusRequester = repsFocus,
                    modifier = Modifier.weight(1f),
                )
            }

            ExerciseTrackingType.REPS_ONLY -> NumberField(
                value = repsText,
                onValueChange = {
                    repsText = it.filter { ch -> ch.isDigit() }
                    onValuesChange(weightKg(), reps(), duration())
                },
                suffix = "회",
                label = "${set.setNumber}세트 횟수",
                imeAction = ImeAction.Done,
                hint = previousReps,
                strongBorder = tinted,
                focusRequester = repsFocus,
                modifier = Modifier.weight(2f),
            )

            ExerciseTrackingType.TIME -> {
                NumberField(
                    value = minutesText,
                    onValueChange = {
                        minutesText = it.filter { ch -> ch.isDigit() }.take(3)
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    suffix = "분",
                    label = "${set.setNumber}세트 시간(분)",
                    imeAction = ImeAction.Next,
                    hint = previousMinutes,
                    strongBorder = tinted,
                    focusRequester = minutesFocus,
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    value = secondsText,
                    onValueChange = {
                        secondsText = it.filter { ch -> ch.isDigit() }.take(4)
                        onValuesChange(weightKg(), reps(), duration())
                    },
                    suffix = "초",
                    label = "${set.setNumber}세트 시간(초)",
                    imeAction = ImeAction.Done,
                    hint = previousSeconds,
                    strongBorder = tinted,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (showComplete) {
            val missing = if (trackingType == ExerciseTrackingType.TIME) "시간을" else "횟수를"
            CompleteButton(
                completed = set.completed,
                ready = hasValue,
                missing = missing,
                onClick = {
                    if (set.completed || hasValue) {
                        onToggleCompleted(weightKg(), reps(), duration())
                    } else {
                        val target = if (trackingType == ExerciseTrackingType.TIME) minutesFocus else repsFocus
                        runCatching { target.requestFocus() }
                    }
                },
            )
        }
    }

    if (confirmRemove) {
        ConfirmDialog(
            title = "세트를 삭제할까요?",
            message = "${set.setNumber}번 세트의 기록이 사라지고 되돌릴 수 없습니다.",
            confirmLabel = "삭제",
            destructive = true,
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
 * 끝나면 주황 면에 검정 체크로 바뀐다(색 + 체크 표시 + 접근성 설명이 함께 바뀐다).
 *
 * 횟수(시간)를 아직 안 적었으면 옅게 보이지만 누를 수는 있다. 누르면 비어 있는 칸으로 가서
 * 무엇을 적어야 하는지 알려 준다. 화면 읽기 도구에도 같은 안내를 상태로 말해 준다.
 */
@Composable
private fun CompleteButton(completed: Boolean, ready: Boolean, missing: String, onClick: () -> Unit) {
    val colors = MaterialTheme.healthColors
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = MaterialTheme.shapes.small
    val waiting = !completed && !ready
    Box(
        modifier = Modifier
            .size(52.dp)
            .alpha(if (waiting) 0.6f else 1f)
            .clip(shape)
            .background(if (completed) colors.accent else MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics { if (waiting) stateDescription = "$missing 먼저 입력해 주세요" }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = if (completed) "세트 완료 취소" else "세트 완료",
            tint = if (completed) colors.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
    }
}

/** 세트 번호 메뉴에서 고를 수 있는 종류. 가장 흔한 순서로 둔다. */
private val SetTypeChoices = listOf(SetType.NORMAL, SetType.WARMUP, SetType.DROP, SetType.FAILURE)

/**
 * 세트 번호. 누르면 메뉴가 열려 종류(본세트 · 워밍업 · 드롭 · 실패)를 고르거나 세트를 지운다.
 * 본세트는 숫자만, 그 밖의 종류는 상자로 감싸 구분한다(색에만 기대지 않는다).
 */
@Composable
private fun SetNumberChip(
    set: WorkoutSet,
    highlighted: Boolean,
    onSetTypeChange: ((SetType) -> Unit)?,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val special = set.setType != SetType.NORMAL
    val label = set.setType.shortLabel.ifEmpty { "${set.setNumber}" }
    val ink = if (highlighted) MaterialTheme.healthColors.accent else MaterialTheme.colorScheme.onSurface
    // 웨이트 원판 모양. 끝낸 세트는 주황 테두리, 워밍업 · 드롭 · 실패는 글자(W · D · F)로 구분한다(색에만 기대지 않는다).
    val ring = when {
        highlighted -> MaterialTheme.healthColors.accent
        special -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val tag = Modifier
        .size(36.dp)
        .border(4.dp, ring, CircleShape)

    // W · D · F 한 글자만으로는 화면 읽기 도구가 무엇인지 알 수 없다. 번호와 종류, 누르면 메뉴가 열린다는 것을 말해 준다.
    val description = "${set.setNumber}번 세트, ${set.setType.label}. 누르면 메뉴가 열립니다"
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 48.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.DropdownList) { menuOpen = true },
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = tag, contentAlignment = Alignment.Center) {
            Text(text = label, style = MaterialTheme.typography.titleSmall, color = ink)
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (onSetTypeChange != null) {
                SetTypeChoices.forEach { type ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(type.label)
                                if (!type.countsTowardVolume) {
                                    // 워밍업을 고르면 볼륨 · 기록에서 빠진다. 고르기 전에 알려 둔다.
                                    Text(
                                        text = "볼륨·기록 집계에서 제외",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            if (type == set.setType) {
                                Icon(Icons.Filled.Check, contentDescription = "선택됨")
                            } else {
                                Spacer(Modifier.size(24.dp))
                            }
                        },
                        onClick = {
                            menuOpen = false
                            if (type != set.setType) onSetTypeChange(type)
                        },
                    )
                }
                HorizontalDivider()
            }
            val danger = MaterialTheme.colorScheme.error
            DropdownMenuItem(
                text = { Text("세트 삭제", color = danger) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = danger) },
                onClick = {
                    menuOpen = false
                    onRemove()
                },
            )
        }
    }
}

/**
 * 숫자 입력칸. 칸이 좁은 폰(360dp)에서도 "102.5kg" 같은 값이 잘리지 않게 두 가지를 한다.
 *
 * - 안쪽 좌우 여백을 기본(16dp)보다 줄인다([FieldPadding]). 숫자가 이 앱의 핵심 정보다.
 * - 그래도 안 들어오면(큰 글자 설정 등) 글자 크기를 [MinValueSize] 까지 줄여 한 줄에 맞춘다.
 *
 * [hint] 는 비어 있을 때만 보이는 "지난번 값"이다. 값처럼 보이지 않게 굵기를 낮추고
 * 화면 읽기 도구에는 칸 설명으로만 알려 준다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    suffix: String,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Number,
    imeAction: ImeAction = ImeAction.Next,
    hint: String = "",
    strongBorder: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 입력한 값이 이 화면의 핵심이라 크고 굵은 숫자로, 폭을 맞춰 자리가 흔들리지 않게 한다.
    val baseStyle = MaterialTheme.typography.displaySmall.copy(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        textAlign = TextAlign.Center,
        color = scheme.onSurface,
    )
    val suffixStyle = MaterialTheme.typography.labelMedium
    // 테두리는 배경과 3:1 이상이 되는 outline 을 쓴다(연한 구분선 색은 흰 바탕에서 1.3:1 이라 칸이 안 보인다).
    // 테두리 대신 한 단계 밝은 면으로 칸을 구분한다(표처럼 보이지 않게). 포커스를 받으면 주황 테두리가 나타난다.
    val colors = OutlinedTextFieldDefaults.colors(
        unfocusedBorderColor = Color.Transparent,
        focusedBorderColor = MaterialTheme.healthColors.accent,
        unfocusedContainerColor = scheme.surfaceContainerHigh,
        focusedContainerColor = scheme.surfaceContainerHigh,
        cursorColor = MaterialTheme.healthColors.accent,
    )

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val style = remember(value, hint, maxWidthPx, baseStyle, suffix, suffixStyle, measurer, density) {
            if (maxWidthPx == Constraints.Infinity) {
                baseStyle
            } else {
                val suffixPx = measurer.measure(suffix, suffixStyle, softWrap = false, maxLines = 1).size.width
                val chromePx = with(density) { (FieldPadding * 2 + SuffixGap).roundToPx() } + suffixPx
                measurer.fitStyle(value.ifEmpty { hint }, baseStyle, maxWidthPx - chromePx, MinValueSize)
            }
        }
        val description = if (hint.isNotEmpty() && value.isEmpty()) "$label, 지난번 $hint$suffix" else label

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            // 라벨 글자는 보이지 않게 두지만(칸이 좁다) 화면 읽기 도구에는 "3세트 중량"처럼 알려 준다.
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = FieldMinHeight)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .semantics { contentDescription = description },
            singleLine = true,
            textStyle = style,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            cursorBrush = SolidColor(scheme.onSurface),
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                OutlinedTextFieldDefaults.DecorationBox(
                    value = value,
                    innerTextField = {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (value.isEmpty() && hint.isNotEmpty()) {
                                Text(
                                    text = hint,
                                    style = style.copy(fontWeight = FontWeight.Medium, color = scheme.onSurfaceVariant),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.clearAndSetSemantics { },
                                )
                            }
                            innerTextField()
                        }
                    },
                    enabled = true,
                    singleLine = true,
                    visualTransformation = VisualTransformation.None,
                    interactionSource = interactionSource,
                    suffix = { Text(suffix, style = suffixStyle) },
                    colors = colors,
                    contentPadding = PaddingValues(horizontal = FieldPadding, vertical = 12.dp),
                )
            },
        )
    }
}

/** 입력칸 안쪽 좌우 여백. 기본(16dp)이면 360dp 폭에서 숫자 자리가 30dp 남짓밖에 안 남는다. */
private val FieldPadding = 8.dp

/** 숫자와 단위("kg") 사이 간격. */
private val SuffixGap = 2.dp

/** 입력칸 최소 높이. 옆의 완료 버튼(52dp)과 맞춘다. */
private val FieldMinHeight = 52.dp

/** 값이 길어졌을 때 줄이는 한계. 이보다 작으면 운동 중에 읽기 어렵다. */
private val MinValueSize = 16.sp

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
