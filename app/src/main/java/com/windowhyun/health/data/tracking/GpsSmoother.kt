package com.windowhyun.health.data.tracking

import com.windowhyun.health.domain.model.LocationSample
import kotlin.math.max

/**
 * GPS 좌표의 떨림을 다듬는 칼만 필터.
 *
 * 폰의 GPS 는 가만히 있어도 몇 미터씩 흔들리고, 달리는 중에도 좌우로 지그재그로 찍힌다.
 * 점을 그대로 이으면 실제보다 거리가 길게 나온다(보통 2~5%). 필터는 각 점의 정확도(오차 반경)를
 * 믿는 정도로 쓴다. 정확도가 나쁜 점은 이전 위치를 더 믿고, 좋은 점은 새 위치를 더 믿는다.
 *
 * 위도 · 경도를 각각 따로 다루는 단순한 형태이고(1차원 칼만 필터 두 개), 위치 사이의 이동은
 * "속도 [processNoiseMetersPerSecond] 만큼 어디로든 움직일 수 있다"는 불확실성으로 모델링한다.
 * 속도를 알려 주는 기기에서는 그 속도에 맞춰 불확실성을 키워, 빠르게 달릴 때 필터가 뒤처지지 않게 한다.
 *
 * android 타입에 의존하지 않아 JVM 단위 테스트로 검증한다.
 */
class GpsSmoother(
    private val minProcessNoiseMetersPerSecond: Double = DEFAULT_PROCESS_NOISE,
) {

    private var latitude = 0.0
    private var longitude = 0.0
    private var varianceMeters2 = NO_FIX
    private var timestampMillis = 0L

    val hasFix: Boolean get() = varianceMeters2 >= 0

    /** 새 구간을 시작한다. 일시정지 전후의 위치를 섞지 않는다. */
    fun reset() {
        varianceMeters2 = NO_FIX
    }

    /** [sample] 을 반영한 다듬은 위치를 돌려준다. 시각이나 정확도는 원본 그대로 둔다. */
    fun smooth(sample: LocationSample): LocationSample {
        val accuracy = max(sample.accuracyMeters?.toDouble() ?: DEFAULT_ACCURACY, MIN_ACCURACY).let { it * it }
        if (!hasFix) {
            latitude = sample.latitude
            longitude = sample.longitude
            varianceMeters2 = accuracy
            timestampMillis = sample.timestamp
            return sample
        }

        val elapsedMillis = sample.timestamp - timestampMillis
        if (elapsedMillis > 0) {
            // 달리는 속도가 빠를수록 "이전 위치에서 많이 벗어났을 수 있다"고 본다.
            val speed = sample.speedMps?.toDouble()?.takeIf { it >= 0 } ?: 0.0
            val noise = max(minProcessNoiseMetersPerSecond, speed * SPEED_NOISE_FACTOR)
            varianceMeters2 += elapsedMillis * noise * noise / 1_000.0
            timestampMillis = sample.timestamp
        }

        val gain = varianceMeters2 / (varianceMeters2 + accuracy)
        latitude += gain * (sample.latitude - latitude)
        longitude += gain * (sample.longitude - longitude)
        varianceMeters2 = (1 - gain) * varianceMeters2

        return sample.copy(latitude = latitude, longitude = longitude)
    }

    companion object {
        /** 속도를 모를 때 쓰는 기본 불확실성(m/s). 조깅(약 3m/s)보다 약간 크게 잡아 뒤처지지 않게 한다. */
        const val DEFAULT_PROCESS_NOISE = 4.0

        /** 속도를 알 때, 불확실성을 속도의 몇 배로 볼지. */
        private const val SPEED_NOISE_FACTOR = 1.5

        private const val NO_FIX = -1.0
        private const val DEFAULT_ACCURACY = 15.0
        private const val MIN_ACCURACY = 1.0
    }
}
