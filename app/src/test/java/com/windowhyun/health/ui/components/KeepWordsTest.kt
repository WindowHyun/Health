package com.windowhyun.health.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * 한국어는 안드로이드에서 글자(음절) 사이 어디서든 줄이 바뀐다("진/동으로", "8세/트").
 * [keepWords] 는 한 단어 안의 글자를 보이지 않는 WORD JOINER 로 묶어 공백에서만 줄이 바뀌게 한다.
 */
class KeepWordsTest {

    // 눈에 보이지 않는 글자(U+2060)라 이스케이프로 적는다. 소스에 그대로 두면 편집기가 지워도 알 수 없다.
    private val joiner = "⁠"

    @Test
    fun `syllables inside one word are joined`() {
        assertThat("진동으로".keepWords()).isEqualTo("진${joiner}동${joiner}으${joiner}로")
    }

    @Test
    fun `a digit and the hangul after it are joined`() {
        // 큰 글자에서 "8세/트" 로 갈라지던 경우.
        assertThat("8세트".keepWords()).isEqualTo("8${joiner}세${joiner}트")
        assertThat("1시간 8분".keepWords()).isEqualTo("1${joiner}시${joiner}간 8${joiner}분")
    }

    @Test
    fun `lines can still break at spaces and newlines`() {
        assertThat("운동 시작".keepWords()).isEqualTo("운${joiner}동 시${joiner}작")
        assertThat("위치를\n거리".keepWords()).isEqualTo("위${joiner}치${joiner}를\n거${joiner}리")
        assertThat("가 · 나".keepWords()).isEqualTo("가 · 나")
    }

    @Test
    fun `text without hangul is returned as it is`() {
        for (text in listOf("", "a", "12.5kg", "Epley 1RM", "5'40\"", "·", "→")) {
            assertThat(text.keepWords()).isEqualTo(text)
        }
    }

    @Test
    fun `removing the joiners gives the original text back`() {
        val original = "멈춰서 자동 일시정지했어요 · 움직이면 이어집니다 (12.5kg)"
        assertThat(original.keepWords().replace(joiner, "")).isEqualTo(original)
    }

    @Test
    fun `applying it twice changes nothing more`() {
        val once = "끝내면 이어서 기록할 수 없습니다.".keepWords()
        assertThat(once.keepWords()).isEqualTo(once)
    }
}
