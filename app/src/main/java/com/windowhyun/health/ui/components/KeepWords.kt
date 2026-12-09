package com.windowhyun.health.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign

/** 글자 사이에 끼워도 보이지 않고 폭도 없는 문자(U+2060 WORD JOINER). 앞뒤 글자 사이에서 줄이 바뀌지 않게 한다. */
private const val WORD_JOINER = '\u2060'

/**
 * 한국어 줄바꿈이 단어 중간("진/동으로", "8세/트")에서 일어나지 않게 한다.
 *
 * 안드로이드는 한글 음절 사이를 어디서든 줄바꿈 자리로 본다. Compose 의 `LineBreak.Paragraph / Heading / Phrase`
 * 로도 막히지 않아서, 한글이 들어 있는 단어(공백으로 나뉜 덩어리)의 글자 사이에 [WORD_JOINER] 를 넣는다.
 * 그러면 줄은 공백에서만 바뀐다.
 *
 * 한 줄에 들어가는 짧은 글자(버튼 · 숫자 · 칩)에는 쓰지 않는다. 설명문 · 안내문 · 빈 상태처럼, 또는
 * 글자를 키우면 두 줄이 되는 설정 행 제목처럼 여러 줄이 될 수 있는 글자에 쓴다.
 * 화면 읽기 도구가 이 글자를 그대로 읽지 않도록 [readAs] 와 함께 쓴다.
 */
fun String.keepWords(): String {
    if (length < 2) return this
    val out = StringBuilder(length * 2)
    for (i in indices) {
        val ch = this[i]
        if (i > 0 && joinsBetween(this[i - 1], ch)) out.append(WORD_JOINER)
        out.append(ch)
    }
    return out.toString()
}

/**
 * [keepWords] 로 바꾼 글자의 접근성 글자를 원래 글자로 되돌린다. `Text(text = s.keepWords(), modifier = Modifier.readAs(s))`.
 *
 * 설명(contentDescription)이 아니라 글자(text) 속성을 덮어쓴다. 설명으로 하면 줄 전체를 하나로 묶는 목록 행 안에서
 * 같은 행의 다른 글자(제목 · 시간)가 읽기에서 빠진다. 글자 속성이면 묶였을 때도 그대로 이어서 읽힌다.
 */
fun Modifier.readAs(original: String): Modifier = semantics { text = AnnotatedString(original) }

/**
 * [Text] 에 [keepWords] 와 [readAs] 를 한꺼번에 적용한 것. 여러 줄이 될 수 있는 설명글 · 안내문에 쓴다.
 * 인자 이름이 [Text] 와 같아서, 쓰던 `Text(` 를 `WordText(` 로 바꾸면 된다.
 */
@Composable
fun WordText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    textAlign: TextAlign? = null,
) {
    val joined = remember(text) { text.keepWords() }
    Text(
        text = joined,
        modifier = modifier.readAs(text),
        color = color,
        style = style,
        textAlign = textAlign,
    )
}

private fun joinsBetween(previous: Char, next: Char): Boolean {
    if (previous.isWhitespace() || next.isWhitespace()) return false
    if (previous == WORD_JOINER || next == WORD_JOINER) return false
    return isHangul(previous) || isHangul(next)
}

private fun isHangul(ch: Char): Boolean =
    ch in '가'..'힣' || // 완성형 음절
        ch in 'ᄀ'..'ᇿ' || // 자모
        ch in '㄰'..'㆏' // 호환 자모
