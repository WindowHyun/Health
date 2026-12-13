package com.windowhyun.health.core.util

import java.net.URLEncoder

/**
 * 종목의 자세 영상 안내.
 *
 * 영상을 앱에 넣거나 서버에서 내려받지 않는다. 영상은 제작 · 저작권 · 보관 비용이 크고, 이 앱은
 * 서버가 없다. 대신 종목 이름으로 유튜브 검색 결과를 연다. 앱이 하는 일은 주소를 만드는 것뿐이라
 * 인터넷 권한도 필요 없다(브라우저나 유튜브 앱이 연다).
 */
object ExerciseGuide {

    private const val SEARCH_URL = "https://www.youtube.com/results?search_query="

    /** [exerciseName] 의 올바른 자세를 설명하는 영상을 찾는 검색 주소. */
    fun videoSearchUrl(exerciseName: String): String {
        val query = "${exerciseName.trim()} 운동 자세"
        return SEARCH_URL + URLEncoder.encode(query, Charsets.UTF_8.name())
    }
}
