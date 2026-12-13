package com.windowhyun.health.data.tracking

import com.windowhyun.health.domain.model.LocationSample
import kotlin.math.cos
import kotlin.math.max

/**
 * GPS 좌표의 떨림을 다듬는 칼만 필터(등속 모델).
 *
 * 폰의 GPS 는 가만히 있어도 몇 미터씩 흔들리고, 달리는 중에도 좌우로 지그재그로 찍힌다.
 * 점을 그대로 이으면 실제보다 거리가 길게 나온다(보통 2~5%).
 *
 * 위치와 속도를 함께 추정한다. "러너는 방금 전 속도로 계속 간다"고 보고 다음 위치를 예측한 뒤,
 * 새 측정값을 각 점의 정확도(오차 반경)만큼만 믿고 섞는다. 정확도가 나쁜 점은 예측을 더 믿고,
 * 좋은 점은 측정을 더 믿는다. 위치만 보는 단순한 필터와 달리 일정한 속도로 달릴 때 뒤처지지 않아서,
 * 거리를 깎아 먹지 않는다(뒤처지면 종료 직전 몇 미터가 빠진다).
 *
 * 기기가 "거의 멈췄다"고 알려 주면(도플러 속도 [STOPPED_SPEED_MPS] 이하) 속도를 0 으로 고정해,
 * 신호등에서 기다리는 동안 떨림이 거리로 쌓이지 않게 한다.
 *
 * 동서·남북 두 축은 오차가 같으므로 한 쌍의 공분산을 공유한다. 구간 시작점을 원점으로 둔 평면(미터)에서
 * 계산하고 다시 위도·경도로 돌려준다.
 *
 * android 타입에 의존하지 않아 JVM 단위 테스트로 검증한다.
 */
class GpsSmoother(
    /** 러너의 가속도 불확실성(m/s²). 클수록 측정값을 더 따라가고(덜 부드럽고), 작을수록 더 부드럽다. */
    private val accelerationNoise: Double = DEFAULT_ACCELERATION_NOISE,
) {

    private var originLat = 0.0
    private var originLon = 0.0
    private var metersPerDegreeLon = METERS_PER_DEGREE_LAT

    private var east = 0.0
    private var north = 0.0
    private var velocityEast = 0.0
    private var velocityNorth = 0.0

    // 두 축이 공유하는 공분산 [[positionVar, cross], [cross, velocityVar]].
    private var positionVar = NO_FIX
    private var crossVar = 0.0
    private var velocityVar = 0.0
    private var timestampMillis = 0L

    val hasFix: Boolean get() = positionVar >= 0

    /** 새 구간을 시작한다. 일시정지 전후의 위치를 섞지 않는다. */
    fun reset() {
        positionVar = NO_FIX
    }

    /** [sample] 을 반영한 다듬은 위치를 돌려준다. 시각이나 정확도는 원본 그대로 둔다. */
    fun smooth(sample: LocationSample): LocationSample {
        val accuracy = max(sample.accuracyMeters?.toDouble() ?: DEFAULT_ACCURACY, MIN_ACCURACY)
        val measurementVar = accuracy * accuracy

        if (!hasFix) {
            originLat = sample.latitude
            originLon = sample.longitude
            metersPerDegreeLon = METERS_PER_DEGREE_LAT * cos(Math.toRadians(originLat))
            east = 0.0
            north = 0.0
            velocityEast = 0.0
            velocityNorth = 0.0
            positionVar = measurementVar
            crossVar = 0.0
            velocityVar = INITIAL_VELOCITY_VAR
            timestampMillis = sample.timestamp
            return sample
        }

        predict(seconds = (sample.timestamp - timestampMillis) / 1_000.0)
        timestampMillis = max(timestampMillis, sample.timestamp)

        val measuredEast = (sample.longitude - originLon) * metersPerDegreeLon
        val measuredNorth = (sample.latitude - originLat) * METERS_PER_DEGREE_LAT

        val innovationVar = positionVar + measurementVar
        val positionGain = positionVar / innovationVar
        val velocityGain = crossVar / innovationVar
        val innovationEast = measuredEast - east
        val innovationNorth = measuredNorth - north
        east += positionGain * innovationEast
        north += positionGain * innovationNorth
        velocityEast += velocityGain * innovationEast
        velocityNorth += velocityGain * innovationNorth
        val newPositionVar = (1 - positionGain) * positionVar
        val newCrossVar = (1 - positionGain) * crossVar
        velocityVar -= velocityGain * crossVar
        positionVar = newPositionVar
        crossVar = newCrossVar

        // 기기가 멈췄다고 알려 주면 속도를 0 으로 못 박는다(떨림이 이동으로 쌓이지 않게).
        val speed = sample.speedMps
        if (speed != null && speed <= STOPPED_SPEED_MPS &&
            (sample.speedAccuracyMps ?: 0f) <= MAX_TRUSTED_SPEED_ERROR_MPS
        ) {
            velocityEast = 0.0
            velocityNorth = 0.0
            crossVar = 0.0
            velocityVar = STOPPED_VELOCITY_VAR
        }

        return sample.copy(
            latitude = originLat + north / METERS_PER_DEGREE_LAT,
            longitude = originLon + east / metersPerDegreeLon,
        )
    }

    /** 시간이 [seconds] 지난 만큼 위치를 속도대로 옮기고 불확실성을 키운다. */
    private fun predict(seconds: Double) {
        if (seconds <= 0) return
        val dt = seconds
        east += velocityEast * dt
        north += velocityNorth * dt

        val q = accelerationNoise * accelerationNoise
        val newPositionVar = positionVar + 2 * dt * crossVar + dt * dt * velocityVar +
            q * dt * dt * dt * dt / 4
        val newCrossVar = crossVar + dt * velocityVar + q * dt * dt * dt / 2
        val newVelocityVar = velocityVar + q * dt * dt
        positionVar = newPositionVar
        crossVar = newCrossVar
        velocityVar = newVelocityVar
    }

    companion object {
        /**
         * 러너의 가속도 불확실성(m/s²). 일정한 속도로 달리는 모의 신호로 맞췄다: 1.5 에서는 오차 반경 안에서
         * 흔들리는 신호가 거리를 10% 넘게 부풀렸고, 0.6 에서는 3~4% 였다. 너무 작으면 코너와 출발·정지를 못 따라간다.
         */
        const val DEFAULT_ACCELERATION_NOISE = 0.6

        /** 이 속도 이하면 기기가 "멈췄다"고 한 것으로 본다(m/s). */
        const val STOPPED_SPEED_MPS = 0.3f

        /** 기기가 잰 속도의 오차가 이보다 작을 때만 그 속도를 믿는다(m/s). */
        private const val MAX_TRUSTED_SPEED_ERROR_MPS = 1f

        private const val METERS_PER_DEGREE_LAT = 111_195.0
        private const val NO_FIX = -1.0
        private const val DEFAULT_ACCURACY = 15.0
        private const val MIN_ACCURACY = 1.0

        /** 처음에는 속도를 모른다. 러너가 낼 수 있는 속도(약 5m/s)만큼 불확실하다고 둔다. */
        private const val INITIAL_VELOCITY_VAR = 25.0

        /** 멈췄다고 못 박은 뒤의 속도 불확실성. 0 이면 다시 움직일 때 반응이 늦다. */
        private const val STOPPED_VELOCITY_VAR = 0.25
    }
}
