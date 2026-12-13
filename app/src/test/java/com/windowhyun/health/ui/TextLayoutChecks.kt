package com.windowhyun.health.ui

import androidx.compose.ui.text.TextLayoutResult

/**
 * 글자가 줄이 바뀌었거나 "…" 로 줄었거나 칸 밖으로 잘렸는지.
 *
 * [TextLayoutResult.hasVisualOverflow] 는 쓰지 않는다. 한 줄로 두는(softWrap = false) 글자는 칸에 여유가 있어도
 * 항상 true 로 나온다(문단 폭은 칸의 최대 폭인데 글자 칸은 글자 폭만큼만 줄어들기 때문이다).
 * 대신 줄 수, "…" 로 줄었는지, 글자의 오른쪽 끝이 칸 폭을 넘는지(말줄임 없이 잘리는 Clip 의 경우)를 본다.
 */
val TextLayoutResult.isCutOffOrWrapped: Boolean
    get() = lineCount > 1 ||
        multiParagraph.didExceedMaxLines ||
        (0 until lineCount).any { line -> isLineEllipsized(line) || getLineRight(line) > size.width + ROUNDING_PX }

/** 글자 폭을 올림하는 오차. */
private const val ROUNDING_PX = 1f
