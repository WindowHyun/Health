package com.windowhyun.health.domain.model

/** 이 기기에서 Health Connect 를 쓸 수 있는 정도. */
enum class HealthConnectStatus {
    /** 이 기기가 Health Connect 를 지원하지 않는다. */
    UNSUPPORTED,

    /** 앱이 없거나 업데이트가 필요하다(Android 13 이하는 별도 앱, 14 이상은 시스템에 들어 있다). */
    NEEDS_INSTALL,

    AVAILABLE,
}

/** 한 운동 구간의 심박 요약. 심박계(워치 등)가 Health Connect 에 올린 값으로 만든다. */
data class HeartRateSummary(
    val averageBpm: Int,
    val maxBpm: Int,
    val minBpm: Int,
)
