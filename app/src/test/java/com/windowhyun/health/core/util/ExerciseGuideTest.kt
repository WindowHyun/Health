package com.windowhyun.health.core.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.net.URLDecoder

class ExerciseGuideTest {

    @Test
    fun `search url is a youtube results page`() {
        val url = ExerciseGuide.videoSearchUrl("벤치프레스")
        assertThat(url).startsWith("https://www.youtube.com/results?search_query=")
    }

    @Test
    fun `query contains the exercise name and a posture hint`() {
        val url = ExerciseGuide.videoSearchUrl("인클라인 덤벨 프레스")
        val query = URLDecoder.decode(url.substringAfter("search_query="), "UTF-8")
        assertThat(query).isEqualTo("인클라인 덤벨 프레스 운동 자세")
    }

    @Test
    fun `special characters cannot break out of the query`() {
        val url = ExerciseGuide.videoSearchUrl("A&B=C#D %20")
        val raw = url.substringAfter("search_query=")
        assertThat(raw).doesNotContain("&")
        assertThat(raw).doesNotContain("#")
        assertThat(raw).doesNotContain(" ")
        assertThat(URLDecoder.decode(raw, "UTF-8")).isEqualTo("A&B=C#D %20 운동 자세")
    }

    @Test
    fun `surrounding spaces are trimmed`() {
        val url = ExerciseGuide.videoSearchUrl("  스쿼트  ")
        assertThat(URLDecoder.decode(url.substringAfter("search_query="), "UTF-8")).isEqualTo("스쿼트 운동 자세")
    }
}
